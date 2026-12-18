package com.egron.lampan.raop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * The code shown on a TV belongs to the connection that requested it, so the
 * request and the whole pair-setup must share one connection.
 */
class AirPlay2CodePairingTest {

    /** Reads one RTSP request; returns its first line. */
    private fun readRequest(input: InputStream): String? {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val next = input.read()
            if (next < 0) return null
            head.append(next.toChar())
        }
        val length = Regex("Content-Length: (\\d+)", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.get(1)?.toInt() ?: 0
        repeat(length) { input.read() }
        return head.lineSequence().first()
    }

    private fun respond(output: java.io.OutputStream, body: ByteArray = ByteArray(0)) {
        output.write("RTSP/1.0 200 OK\r\nCSeq: 1\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray())
        output.write(body)
        output.flush()
    }

    /** A syntactically valid M2: 16-byte salt and a 384-byte public key of 2. */
    private val fakeM2 = HomeKitTlv.encode(
        HomeKitTlvType.STATE to byteArrayOf(2),
        HomeKitTlvType.SALT to ByteArray(16) { it.toByte() },
        HomeKitTlvType.PUBLIC_KEY to ByteArray(384).also { it[383] = 2 },
    )

    /** Rejects M3 the way a receiver does for a wrong code (error 2 = authentication). */
    private val wrongCodeM4 = HomeKitTlv.encode(
        HomeKitTlvType.STATE to byteArrayOf(4),
        HomeKitTlvType.ERROR to byteArrayOf(2),
    )

    @Test
    fun codeRequestAndPairSetupShareOneConnection() {
        val connections = AtomicInteger()
        val requests = mutableListOf<String>()
        ServerSocket(0).use { server ->
            val receiver = thread(isDaemon = true) {
                server.accept().use { socket ->
                    connections.incrementAndGet()
                    val input = socket.getInputStream()
                    val output = socket.getOutputStream()
                    while (true) {
                        val request = readRequest(input) ?: break
                        synchronized(requests) { requests += request }
                        when {
                            request.startsWith("POST /pair-pin-start") -> respond(output)
                            request.startsWith("POST /pair-setup") && requests.count { it.startsWith("POST /pair-setup") } == 1 ->
                                respond(output, fakeM2)
                            else -> respond(output, wrongCodeM4)
                        }
                    }
                }
            }

            val pairing = AirPlay2Client("127.0.0.1", server.localPort).startCodePairing()
            val wrongCode = runCatching { pairing.finish("1234") }.exceptionOrNull()
            pairing.close()
            receiver.join(2_000)

            assertEquals(1, connections.get())
            assertEquals(
                listOf("POST /pair-pin-start", "POST /pair-setup", "POST /pair-setup"),
                synchronized(requests) { requests.map { it.substringBefore(" RTSP") } },
            )
            assertTrue("expected wrong-code error, got $wrongCode", wrongCode is AirPlay2WrongCodeException)
        }
    }
}

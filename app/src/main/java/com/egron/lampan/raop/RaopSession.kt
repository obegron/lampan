package com.egron.lampan.raop

import android.util.Log
import com.egron.lampan.BuildConfig
import com.egron.lampan.NowPlayingInfo
import java.net.DatagramSocket
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.SecureRandom
import java.security.Security
import java.util.Random
import org.bouncycastle.crypto.AsymmetricCipherKeyPair
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.jce.provider.BouncyCastleProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RaopSession(private var host: String, private val port: Int = 7000, private val logCallback: ((String) -> Unit)? = null) {
    private val TAG = "RaopSession"
    private val client = RtspClient(
        host,
        port,
        logBinaryBodies = false,
        logCallback = logCallback,
    )
    private var sessionId: String? = null
    private var clientInstance: String? = null
    private var activeRemote: String? = null
    private var serverSession: String? = null
    private val metadataLock = Any()
    @Volatile private var metadataReady = false
    @Volatile private var metadataSupported = true
    private var lastMetadataKey: String? = null
    private var lastArtworkHash: Int? = null
    private var lastProgressKey: String? = null
    private var clientControlSocket: DatagramSocket? = null
    private var clientTimingSocket: DatagramSocket? = null
    private var clientAudioSocket: DatagramSocket? = null
    
    private var serverAudioPort: Int = -1
    private var serverControlPort: Int = -1
    private var serverTimingPort: Int = -1
    private var serverAddress: InetAddress? = null
    private val scope = CoroutineScope(Dispatchers.IO)
    
    private var rtpSeqNum = 0
    private var rtpTimestamp = 0L
    private var ssrc = 0
    private var packetCount = 0L
    private var firstSyncSent = false
    private val syncTimeline = RtpNtpTimeline()
    internal var networkClock = NetworkClock()
    @Volatile private var timingRequestsReceived = 0
    private var classicCrypto: ClassicRaopCrypto? = null
    private val encoder = AlacEncoder()
    private val random = Random() 

    // Force L16 PCM mode via "Uncompressed ALAC"
    private val useL16 = true

    private fun log(msg: String) {
        Log.i(TAG, msg)
        logCallback?.invoke(msg)
    }

    // New method for integration tests to set internal state directly
    fun setupForTest(testSessionId: String, testClientInstance: String, testHost: String, testServerAudioPort: Int, testServerSession: String?, testClientAudioSocket: DatagramSocket?, testClientControlSocket: DatagramSocket?, testServerControlPort: Int) {
        this.host = testHost 
        this.sessionId = testSessionId
        this.clientInstance = testClientInstance
        this.serverAudioPort = testServerAudioPort
        this.serverControlPort = testServerControlPort
        this.serverSession = testServerSession
        this.clientAudioSocket = testClientAudioSocket
        this.clientControlSocket = testClientControlSocket
        try {
            this.serverAddress = InetAddress.getByName(testHost)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun connect(initialVolume: Float = 1.0f) {
        client.connect()
        
        if (sessionId == null) { 
            sessionId = (Math.abs(random.nextInt()) % 1000000000 + 100000000).toString() 
        }
        
        // Start from the neutral RTP origin used by the proven Sonos RAOP flow.
        // The receiver uses the RECORD values to establish its initial timeline.
        rtpSeqNum = 0
        rtpTimestamp = 0L
        ssrc = 0
        packetCount = 0
        firstSyncSent = false
        syncTimeline.reset()
        timingRequestsReceived = 0
        classicCrypto = null
        
        if (clientInstance == null) { 
            val clientInstanceBytes = ByteArray(8)
            random.nextBytes(clientInstanceBytes)
            clientInstance = clientInstanceBytes.joinToString("") { "%02X".format(it) }
        }
        if (activeRemote == null) { 
            activeRemote = Math.abs(random.nextInt()).toString() 
        }
        
        val clientIp = getLocalIpAddress() ?: "127.0.0.1"
        log("RaopSession: Client IP is $clientIp, Target: $host:$port")

        serverAddress = InetAddress.getByName(host)

        val options = client.sendRequest("OPTIONS", "*", mapOf(
            "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}",
            "DACP-ID" to clientInstance!!,
            "Client-Instance" to clientInstance!!
        ))
        log("OPTIONS code ${options.code}")
        if (options.code == 401 || options.code == 403) {
            throw IllegalStateException(
                "AirPlay 1 OPTIONS rejected: RTSP ${options.code}. " +
                    "The receiver may require pairing or different access settings, even if no " +
                    "AirPlay password is set. For HomePod or newer Apple receivers, " +
                    "try selecting AirPlay 2 in Lampan and leave the password blank " +
                    "if none is configured. Also check the receiver's AirPlay access settings.",
            )
        }

        val bcClientKeyPair = generateCurve25519KeyPairBouncyCastle()
        val clientPublicKeyBytes = (bcClientKeyPair.public as X25519PublicKeyParameters).encoded
        
        val authRequestBody = ByteArray(33)
        authRequestBody[0] = 0x01.toByte() 
        System.arraycopy(clientPublicKeyBytes, 0, authRequestBody, 1, 32)
        
        val authSetupHeaders = mapOf(
           "Content-Type" to "application/octet-stream",
           "Client-Instance" to clientInstance!!,
           "DACP-ID" to clientInstance!!,
           "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}"
        )
        
        val authSetup = if (receiverMayImplementAuthSetup(options)) {
            client.sendRequest("POST", "/auth-setup", authSetupHeaders, rawBody = authRequestBody)
                .also { log("AUTH-SETUP code ${it.code}") }
        } else {
            log("OPTIONS does not list POST; skipping auth-setup")
            null
        }
        if (authSetup != null && shouldUseRaopAuthSetupKey(authSetup)) {
            val serverPublicKey = client.parseAuthSetupResponse(authSetup.rawBody)
            val agreement = X25519Agreement()
            agreement.init(bcClientKeyPair.private)
            val sharedSecret = ByteArray(agreement.agreementSize)
            agreement.calculateAgreement(X25519PublicKeyParameters(serverPublicKey, 0), sharedSecret, 0)
            log("AirPlay 1 auth-setup key exchange completed")
        } else {
            // Legacy receivers use RSA-wrapped AES keys in SDP instead of auth-setup.
            classicCrypto = ClassicRaopCrypto()
            log("Receiver does not implement auth-setup; using classic RAOP AES encryption")
        }

        delay(200)

        // Announce AppleLossless (ALAC)
        val rtpMapLine = "a=rtpmap:96 AppleLossless"

        val sdp = "v=0\r\n" +
             "o=iTunes $sessionId 0 IN IP4 $clientIp\r\n" +
             "s=iTunes\r\n" +
             "c=IN IP4 $host\r\n" + 
             "t=0 0\r\n" +
             "m=audio 0 RTP/AVP 96\r\n" +
             "$rtpMapLine\r\n" +
             "a=fmtp:96 352 0 16 40 10 14 2 255 0 0 44100\r\n" +
             (classicCrypto?.sdpAttributes() ?: "") +
             "a=min-latency:${AirPlaySyncPacket.MIN_LATENCY_FRAMES}"

        val announceHeaders = mapOf(
            "Content-Type" to "application/sdp",
            "Client-Instance" to clientInstance!!,
            "DACP-ID" to clientInstance!!,
            "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}"
        )

        val announce = client.sendRequest("ANNOUNCE", "rtsp://$clientIp/$sessionId", 
            announceHeaders, sdp)
            
        if (announce.code != 200) {
            val errorMsg = "ANNOUNCE failed: ${announce.code}"
            log(errorMsg)
            throw Exception(errorMsg)
        }
        
        delay(200)

        if (clientControlSocket == null) clientControlSocket = DatagramSocket(0)
        if (clientTimingSocket == null) clientTimingSocket = DatagramSocket(0)
        if (clientAudioSocket == null) clientAudioSocket = DatagramSocket(0)
        
        val clientControlPort = clientControlSocket!!.localPort
        val clientTimingPort = clientTimingSocket!!.localPort
        
        log("Opened UDP ports: Control=$clientControlPort, Timing=$clientTimingPort (Wildcard Binding)")
        
        startUdpListener(clientControlSocket!!, "Control")
        startUdpListener(clientTimingSocket!!, "Timing")

        val setupHeaders = mapOf(
             "Client-Instance" to clientInstance!!,
             "DACP-ID" to clientInstance!!,
             "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}",
             "Transport" to "RTP/AVP/UDP;unicast;interleaved=0-1;mode=record;control_port=$clientControlPort;timing_port=$clientTimingPort"
        )
        
        val setup = client.sendRequest("SETUP", "rtsp://$clientIp/$sessionId", setupHeaders)
        if (setup.code != 200) {
            val errorMsg = "SETUP failed: ${setup.code}"
            log(errorMsg)
            throw Exception(errorMsg)
        }
        
        val serverTransportHeader = setup.headers["Transport"]
        if (serverTransportHeader != null) {
            val parts = serverTransportHeader.split(";")
            for (part in parts) {
                val p = part.trim()
                if (p.startsWith("server_port=")) serverAudioPort = p.substringAfter("=").toInt()
                if (p.startsWith("control_port=")) serverControlPort = p.substringAfter("=").toInt()
                if (p.startsWith("timing_port=")) serverTimingPort = p.substringAfter("=").toInt()
            }
            log("Server ports: Audio=$serverAudioPort, Control=$serverControlPort, Timing=$serverTimingPort")
        }

        serverSession = setup.headers["Session"]
        if (serverSession != null) {
            log("Server Session ID: $serverSession")
        }
        
        val recordHeaders = mutableMapOf(
             "Client-Instance" to clientInstance!!,
             "DACP-ID" to clientInstance!!,
             "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}",
             "Range" to "npt=0-",
             "RTP-Info" to "seq=$rtpSeqNum;rtptime=$rtpTimestamp"
        )
        if (serverSession != null) {
            recordHeaders["Session"] = serverSession!!
        } else {
            log("RECORD request sent without Session ID.")
        }
        
        val record = client.sendRequest("RECORD", "rtsp://$clientIp/$sessionId", recordHeaders)
        if (record.code != 200) {
            val errorMsg = "RECORD failed: ${record.code}"
            log(errorMsg)
            throw Exception(errorMsg)
        }


        // Match the RAOP startup order used by the working Sonos path. Sync is
        // sent immediately before the first audio packet in sendFrame().
        setVolume(initialVolume)
        sendProgress()
        log("Initial volume set to $initialVolume")
        metadataReady = true
        // Name the stream even when Android media info isn't available, so
        // receivers show "Lampan" instead of an empty placeholder.
        updateNowPlaying(null)

        // Give the receiver a short, timestamped preroll before live capture.
        // This is part of the known-good Sonos startup flow and ensures its
        // render buffer is primed before the first audible phone sample.
        val silence = ByteArray(FRAMES_PER_PACKET * CHANNELS * BYTES_PER_SAMPLE)
        repeat(STARTUP_SILENCE_PACKETS) {
            sendFrame(silence)
            delay(PACKET_DURATION_MS)
        }
        if (timingRequestsReceived > 0) {
            log(
                "RaopSession: Timing healthy ($timingRequestsReceived request(s)); " +
                    "local=${clientTimingSocket?.localPort}, receiver=$serverTimingPort",
            )
        } else {
            log(
                "RaopSession: Warning: receiver has not contacted timing port " +
                    "${clientTimingSocket?.localPort} (receiver timing=$serverTimingPort)",
            )
        }
    }

    private fun startUdpListener(socket: DatagramSocket, name: String) {
        scope.launch {
            log("UDP $name listener started on port ${socket.localPort}")
            val buffer = ByteArray(2048)
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                while (!socket.isClosed) {
                    packet.length = buffer.size // Reset length
                    socket.receive(packet)
                    val len = packet.length

                    // log("UDP $name received $len bytes from ${packet.address}:${packet.port}: $hex...")
                    
                    if (name == "Timing" && len >= 32 && buffer[0] == 0x80.toByte() && buffer[1] == 0xD2.toByte()) {
                        timingRequestsReceived++
                        if (timingRequestsReceived == 1) {
                            log(
                                "RaopSession: First timing request received " +
                                    "from ${packet.address.hostAddress}:${packet.port}",
                            )
                        }
                        val response = ByteArray(32)
                        response[0] = 0x80.toByte()
                        response[1] = 0xD3.toByte()
                        response[2] = 0x00; response[3] = 0x00
                        System.arraycopy(buffer, 24, response, 8, 8)
                        val nowNtp = ntpFromUnixNanos(networkClock.unixNanos())
                        putLong(response, 16, nowNtp)
                        putLong(response, 24, nowNtp)
                        val reply = DatagramPacket(response, 32, packet.address, packet.port)
                        socket.send(reply)
                        // log("Sent Timing Reply (0xD3) to ${packet.address}:${packet.port}")
                    }
                }
            } catch (e: Exception) {
                if (!socket.isClosed) {
                    log("UDP $name listener error: ${e.message}")
                }
            }
        }
    }
    

    
    private fun putLong(buffer: ByteArray, offset: Int, value: Long) {
        var v = value
        for (i in 7 downTo 0) {
            buffer[offset + i] = (v and 0xFF).toByte()
            v = v shr 8
        }
    }

    // Send UDP Sync Packet (Type 84) to Control Port
    private fun sendSyncPacket(
        first: Boolean,
        ntpTimestamp: Long = ntpFromUnixNanos(
            syncTimeline.unixNanosAt(rtpTimestamp, networkClock.unixNanos()),
        ),
    ) {
        if (serverControlPort == -1 || clientControlSocket == null || serverAddress == null) {
            log("Skipping Sync Packet: serverControlPort=$serverControlPort, socket=${clientControlSocket != null}, address=$serverAddress")
            return
        }
        
        try {
            val packetBytes = AirPlaySyncPacket.encode(first, rtpTimestamp, ntpTimestamp)
            val packet = DatagramPacket(packetBytes, packetBytes.size, serverAddress!!, serverControlPort)
            clientControlSocket?.send(packet)
            // log("Sent Sync Packet (first=$first) to $serverControlPort")
            
        } catch (e: Exception) {
            log("Error sending sync packet: ${e.message}")
        }
    }

    @Synchronized
    fun sendFrame(pcm: ByteArray) {
        if (serverAudioPort == -1 || clientAudioSocket == null) return

        try {
            // Send Sync packet on first frame (if not sent yet) and periodically
            if (!firstSyncSent) {
                syncTimeline.synchronizeAtNanos(rtpTimestamp, networkClock.unixNanos())
                sendSyncPacket(true)
                firstSyncSent = true
            } else if (packetCount > 0 && packetCount % 125L == 0L) {
                sendSyncPacket(false)
            }

            // Use AlacEncoder (Uncompressed ALAC wrapper)
            val encodedData = encoder.encode(pcm)
            
            val packet = RtpPacket(
                payloadType = 96,
                seqNum = rtpSeqNum,
                timestamp = rtpTimestamp,
                ssrc = ssrc,
                data = encodedData,
                marker = packetCount == 0L // Set marker bit for the first audio packet
            )
            
            val plainPacket = packet.toByteArray()
            val packetBytes = classicCrypto?.encryptRaopAudioPacket(plainPacket) ?: plainPacket
            if (serverAddress != null) {
                val dp = DatagramPacket(packetBytes, packetBytes.size, serverAddress!!, serverAudioPort)
                clientAudioSocket?.send(dp)
            }

            if (packetCount == STARTUP_SILENCE_PACKETS.toLong()) {
                log(
                    "RaopSession: First captured-audio RTP packet sent " +
                        "(${packetBytes.size} bytes to ${serverAddress?.hostAddress}:" +
                        "$serverAudioPort, timing requests=$timingRequestsReceived)",
                )
            }
            
            rtpSeqNum = (rtpSeqNum + 1) % 65536
            rtpTimestamp += (pcm.size / 4)
            packetCount++
            
        } catch (e: Exception) {
            log("Send error: ${e.message}")
        }
    }

    /** Map the next audio sample to the same network time as other sessions. */
    fun synchronizeAt(unixTimeMillis: Long) = synchronizeAtNanos(unixTimeMillis * 1_000_000L)

    @Synchronized
    internal fun synchronizeAtNanos(unixTimeNanos: Long) {
        check(serverControlPort in 1..0xFFFF && clientControlSocket != null) {
            "AirPlay 1 session must be connected before synchronization"
        }
        syncTimeline.synchronizeAtNanos(rtpTimestamp, unixTimeNanos)
        sendSyncPacket(first = !firstSyncSent, ntpTimestamp = ntpFromUnixNanos(unixTimeNanos))
        firstSyncSent = true
        log("RaopSession: Shared start scheduled for ${unixTimeNanos / 1_000_000L} at RTP $rtpTimestamp")
    }

    @Synchronized
    internal fun shiftDelay(deltaMillis: Int) {
        syncTimeline.shiftByMillis(deltaMillis)
        sendSyncPacket(first = false)
    }

    fun setVolume(vol: Float, strict: Boolean = false) {
        val clampedVol = vol.coerceIn(0.0f, 1.0f)
        val db = if (clampedVol == 0.0f) -144.0f else (clampedVol * 30.0f) - 30.0f
        
        try {
            val content = "volume: $db\r\n"
            val headers = mutableMapOf(
                "Content-Type" to "text/parameters",
                "Client-Instance" to clientInstance!!,
                "DACP-ID" to clientInstance!!,
                "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}"
            )
            if (serverSession != null) {
                headers["Session"] = serverSession!!
            }
            val response = client.sendRequest("SET_PARAMETER", "rtsp://$host:$port/${sessionId!!}", headers, body = content)
            if (strict) check(response.code in 200..299) { "Receiver rejected volume (RTSP ${response.code})" }
        } catch (e: Exception) {
            if (strict) throw e
            e.printStackTrace()
        }
    }

    private fun sendProgress() {
        val headers = mutableMapOf(
            "Content-Type" to "text/parameters",
            "Client-Instance" to clientInstance!!,
            "DACP-ID" to clientInstance!!,
            "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}",
        )
        serverSession?.let { headers["Session"] = it }
        val response = client.sendRequest(
            "SET_PARAMETER",
            "rtsp://$host:$port/${sessionId!!}",
            headers,
            body = "progress: 0/0/0\r\n",
        )
        log("Initial progress returned RTSP ${response.code}")
    }

    /**
     * Mirrors Android's now-playing information using the RAOP metadata
     * requests: DMAP text, JPEG artwork and progress. Receivers that reject
     * metadata are not asked again for the rest of the session.
     */
    fun updateNowPlaying(info: NowPlayingInfo?) {
        if (!metadataReady || !metadataSupported) return
        synchronized(metadataLock) {
            try {
                sendNowPlaying(info)
            } catch (error: Exception) {
                log("RaopSession: Now-playing update failed: ${error.message}")
            }
        }
    }

    private fun metadataHeaders(contentType: String): Map<String, String> = buildMap {
        put("Content-Type", contentType)
        put("Client-Instance", clientInstance!!)
        put("DACP-ID", clientInstance!!)
        put("User-Agent", "Lampan/${BuildConfig.VERSION_NAME}")
        serverSession?.let { put("Session", it) }
    }

    private fun sendNowPlaying(info: NowPlayingInfo?) {
        val uri = "rtsp://$host:$port/${sessionId ?: return}"
        val rtpTime = rtpTimestamp
        val title = info?.title?.takeIf(String::isNotBlank) ?: "Lampan"
        val artist = info?.artist.orEmpty()
        val album = info?.album.orEmpty()
        val metadataKey = "$title\u0000$artist\u0000$album"
        val trackChanged = metadataKey != lastMetadataKey
        if (trackChanged) {
            val response = client.sendRequest(
                "SET_PARAMETER",
                uri,
                metadataHeaders("application/x-dmap-tagged") + ("RTP-Info" to "rtptime=$rtpTime"),
                rawBody = buildAirPlayDmapMetadata(title = title, artist = artist, album = album),
                logExchange = false,
            )
            if (response.code !in 200..299) {
                metadataSupported = false
                log("RaopSession: Receiver declined now-playing metadata (RTSP ${response.code})")
                return
            }
            lastMetadataKey = metadataKey
            log("RaopSession: Now-playing metadata accepted: $title" + if (artist.isNotEmpty()) " — $artist" else "")
        }

        val artwork = info?.artworkJpeg
        val artworkHash = artwork?.contentHashCode()
        if (artwork != null && (trackChanged || artworkHash != lastArtworkHash)) {
            val response = client.sendRequest(
                "SET_PARAMETER",
                uri,
                metadataHeaders("image/jpeg") + ("RTP-Info" to "rtptime=$rtpTime"),
                rawBody = artwork,
                logExchange = false,
            )
            if (response.code in 200..299) {
                lastArtworkHash = artworkHash
                log("RaopSession: Cover artwork accepted (${artwork.size} bytes)")
            } else {
                log("RaopSession: Cover artwork returned RTSP ${response.code}")
            }
        } else if (trackChanged && artwork == null) {
            lastArtworkHash = null
        }

        val position = info?.positionMs
        val duration = info?.durationMs
        if (position != null && duration != null && duration > 0L) {
            val progress = buildAirPlayProgress(rtpTime, position, duration)
            if (progress != lastProgressKey) {
                val response = client.sendRequest(
                    "SET_PARAMETER",
                    uri,
                    metadataHeaders("text/parameters"),
                    body = "progress: $progress\r\n",
                    logExchange = false,
                )
                if (response.code in 200..299) lastProgressKey = progress
            }
        }
    }

    fun stop() {
        metadataReady = false
        try {
            val headers = mutableMapOf(
                "Client-Instance" to clientInstance!!,
                "DACP-ID" to clientInstance!!,
                "User-Agent" to "Lampan/${BuildConfig.VERSION_NAME}"
            )
            if (serverSession != null) {
                headers["Session"] = serverSession!!
            }
            client.sendRequest("TEARDOWN", "rtsp://$host:$port/${sessionId!!}", headers)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        client.close()
        classicCrypto = null
        clientControlSocket?.close()
        clientTimingSocket?.close()
        clientAudioSocket?.close()
    }
    
    private fun generateCurve25519KeyPairBouncyCastle(): AsymmetricCipherKeyPair {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
        val kpGen = X25519KeyPairGenerator()
        kpGen.init(KeyGenerationParameters(SecureRandom(), 255))
        return kpGen.generateKeyPair()
    }

    private companion object {
        const val FRAMES_PER_PACKET = 352
        const val CHANNELS = 2
        const val BYTES_PER_SAMPLE = 2
        const val STARTUP_SILENCE_PACKETS = 50
        const val PACKET_DURATION_MS = 8L
    }
    
    private fun getLocalIpAddress(): String? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                if (networkInterface.isLoopback || !networkInterface.isUp) continue
                
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (address is Inet4Address) {
                        return address.hostAddress
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }
}

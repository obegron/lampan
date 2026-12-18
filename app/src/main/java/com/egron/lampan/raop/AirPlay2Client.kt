package com.egron.lampan.raop

import java.io.Closeable
import java.security.SecureRandom

data class AirPlay2ConnectResult(
    val connection: AirPlay2Connection,
    val newlyPaired: Boolean,
)

/** A verified, encrypted AirPlay 2 control connection. */
class AirPlay2Connection internal constructor(
    internal val client: RtspClient,
    internal val sessionKeys: HomeKitSessionKeys,
    internal val headers: Map<String, String>,
) : Closeable {
    override fun close() = client.close()
}

/**
 * Establishes the authenticated AirPlay 2 control channel.
 *
 * First use performs HomeKit pair-setup M1-M6 with the receiver password and
 * returns credentials through [onCredentialsCreated]. Later connections use
 * those credentials directly for pair-verify. The final encrypted GET /info
 * validates the control channel before audio SETUP begins.
 */
class AirPlay2Client(
    private val host: String,
    private val port: Int = 7000,
    private val log: (String) -> Unit = {},
) {
    fun connect(
        credentials: HomeKitPairingCredentials?,
        password: String?,
        onCredentialsCreated: (HomeKitPairingCredentials) -> Unit = {},
    ): AirPlay2ConnectResult {
        val identity = SessionIdentity.create()
        val headers = identity.commonHeaders()
        val client = RtspClient(
            host = host,
            port = port,
            logCallback = { message -> log("[AP2 wire] $message") },
            logBinaryBodies = false,
        )

        try {
            log("[AP2] Opening control connection to $host:$port")
            client.connect()
            checked(client.sendRequest("GET", "/info", headers), "GET /info")
            log("[AP2] Receiver information accepted")

            val activeCredentials: HomeKitPairingCredentials
            val newlyPaired: Boolean
            if (credentials == null) {
                val pairingPassword = normalizePairingPassword(
                    password ?: throw AirPlay2ConnectionException(
                        "A receiver password or displayed setup code is required for first pairing",
                    ),
                )
                activeCredentials = pair(client, headers, pairingPassword)
                newlyPaired = true
                onCredentialsCreated(activeCredentials)
                log("[AP2] Pairing identity saved; future connections will not need the password")
            } else {
                activeCredentials = credentials
                newlyPaired = false
                log("[AP2] Using the saved receiver pairing")
            }

            val verify = HomeKitPairVerify(activeCredentials)
            log("[AP2] Pair-verify M1 -> M2")
            val m2 = checked(
                client.sendRequest(
                    "POST",
                    "/pair-verify",
                    headers + pairingHeaders,
                    rawBody = verify.start(),
                ),
                "pair-verify M2",
            )
            log("[AP2] Pair-verify M3 -> M4")
            val m4 = checked(
                client.sendRequest(
                    "POST",
                    "/pair-verify",
                    headers + pairingHeaders,
                    rawBody = verify.continueWithAccessory(m2.rawBody),
                ),
                "pair-verify M4",
            )
            val keys = verify.finish(m4.rawBody)
            log("[AP2] Receiver identity and pair-verify signatures accepted")

            client.enableEncryptedControl(
                HomeKitControlCipher(keys.controlWriteKey, keys.controlReadKey),
            )
            val encryptedInfo = checked(
                client.sendRequest("GET", "/info", headers),
                "encrypted GET /info",
            )
            log("[AP2] Encrypted control connection ready (GET /info ${encryptedInfo.code})")
            return AirPlay2ConnectResult(
                AirPlay2Connection(client, keys, headers),
                newlyPaired,
            )
        } catch (error: Exception) {
            client.close()
            if (isAccessRejection(error)) {
                throw AirPlay2AccessRejectedException(savedPairing = credentials != null, cause = error)
            }
            if (error is AirPlay2ConnectionException) throw error
            throw AirPlay2ConnectionException(
                error.message ?: "AirPlay 2 connection failed",
                error,
            )
        }
    }

    /**
     * Establish an encrypted session with M1-M4 transient pairing. This is
     * intended for explicitly enabled diagnostics and registers no controller.
     */
    internal fun connectTransient(password: String): AirPlay2Connection {
        val identity = SessionIdentity.create()
        val headers = identity.commonHeaders(hkp = "4")
        val client = RtspClient(
            host = host,
            port = port,
            logCallback = { message -> log("[AP2 wire] $message") },
            logBinaryBodies = false,
        )
        try {
            log("[AP2] Opening transient control connection to $host:$port")
            client.connect()
            checked(client.sendRequest("GET", "/info", headers), "GET /info")
            val setup = HomeKitPairSetup()
            val transientHeaders = pairingHeaders + ("X-Apple-HKP" to "4")
            val m2 = checked(
                client.sendRequest(
                    "POST",
                    "/pair-setup",
                    headers + transientHeaders,
                    rawBody = setup.start(transient = true),
                ),
                "transient pair-setup M2",
            )
            val m4 = checked(
                client.sendRequest(
                    "POST",
                    "/pair-setup",
                    headers + transientHeaders,
                    rawBody = setup.continueWithPassword(
                        m2.rawBody,
                        normalizePairingPassword(password),
                    ),
                ),
                "transient pair-setup M4",
            )
            check(setup.continueAfterProof(m4.rawBody) == null)
            val keys = deriveHomeKitSessionKeys(
                setup.transientSessionKey()
                    ?: throw AirPlay2ConnectionException("Missing transient session key"),
            )
            client.enableEncryptedControl(
                HomeKitControlCipher(keys.controlWriteKey, keys.controlReadKey),
            )
            checked(client.sendRequest("GET", "/info", headers), "encrypted GET /info")
            log("[AP2] Transient encrypted control connection ready")
            return AirPlay2Connection(client, keys, headers)
        } catch (error: Exception) {
            client.close()
            if (isAccessRejection(error)) {
                throw AirPlay2AccessRejectedException(savedPairing = false, cause = error)
            }
            if (error is AirPlay2ConnectionException) throw error
            throw AirPlay2ConnectionException(
                error.message ?: "Transient AirPlay 2 connection failed",
                error,
            )
        }
    }

    /**
     * Pairs with a receiver that shows a code on screen (TVs set to "require
     * code"). The code belongs to the connection that requested it: closing
     * the connection discards it, and each new request shows a new code. So
     * [AirPlay2CodePairing] keeps one connection open from the code request
     * until the user has typed the code in.
     */
    fun startCodePairing(): AirPlay2CodePairing {
        val identity = SessionIdentity.create()
        val headers = identity.commonHeaders()
        val client = RtspClient(
            host = host,
            port = port,
            logCallback = { message -> log("[AP2 wire] $message") },
            logBinaryBodies = false,
        )
        try {
            log("[AP2] Asking $host:$port to display a pairing code")
            client.connect()
            checked(client.sendRequest("POST", "/pair-pin-start", headers), "pair-pin-start")
            val setup = HomeKitPairSetup()
            val m2 = pairStart(client, headers, setup)
            throwIfPairingRefused(m2)
            log("[AP2] Receiver is showing a code; waiting for it to be entered")
            return AirPlay2CodePairing(client, headers, setup, m2)
        } catch (error: Exception) {
            client.close()
            throw pairingError(error)
        }
    }

    /** One code-pairing attempt; see [startCodePairing]. Close it when done or cancelled. */
    inner class AirPlay2CodePairing internal constructor(
        private val client: RtspClient,
        private val headers: Map<String, String>,
        private val setup: HomeKitPairSetup,
        private val m2: ByteArray,
    ) : Closeable {
        /** Completes pairing with the code shown on the receiver. */
        fun finish(code: String): HomeKitPairingCredentials =
            try {
                pairFinish(client, headers, setup, m2, normalizePairingPassword(code.trim()))
            } catch (error: HomeKitPairingException) {
                throw if (error.receiverError == HOMEKIT_ERROR_AUTHENTICATION) {
                    AirPlay2WrongCodeException(error)
                } else {
                    pairingError(error)
                }
            } catch (error: Exception) {
                throw pairingError(error)
            }

        override fun close() = client.close()
    }

    /**
     * After repeated wrong codes a receiver answers M2 with an error instead
     * of a challenge, sometimes with the number of seconds to wait.
     */
    private fun throwIfPairingRefused(m2: ByteArray) {
        val fields = runCatching { HomeKitTlv.decode(m2) }.getOrNull() ?: return
        val error = fields[HomeKitTlvType.ERROR]?.firstOrNull()?.toInt()?.and(0xFF) ?: return
        val waitSeconds = fields[HomeKitTlvType.RETRY_DELAY]
            ?.foldIndexed(0L) { index, total, byte -> total or ((byte.toLong() and 0xFF) shl (8 * index)) }
        throw AirPlay2ConnectionException(
            when {
                waitSeconds != null && waitSeconds > 0 ->
                    "The receiver asks to wait $waitSeconds seconds before pairing again."
                error == HOMEKIT_ERROR_MAX_TRIES || error == HOMEKIT_ERROR_BACKOFF ->
                    "Too many pairing attempts. Wait a little, then try again."
                else -> "The receiver refused pairing (error $error)."
            },
        )
    }

    private fun isAccessRejection(error: Throwable): Boolean =
        // Only pairing steps count; an early GET /info refusal says nothing about saved access.
        (error is AirPlay2RtspStatusException && "pair-" in error.step &&
            error.code in ACCESS_REJECTED_STATUSES) ||
            (error is HomeKitPairingException && error.receiverError == HOMEKIT_ERROR_AUTHENTICATION)

    private fun pairingError(error: Exception): Exception = when (error) {
        is AirPlay2ConnectionException -> error
        is java.net.SocketTimeoutException -> AirPlay2ConnectionException(
            "The receiver didn't answer. Accept the AirPlay request on its screen, then try again.",
            error,
        )
        else -> AirPlay2ConnectionException(error.message ?: "Pairing failed", error)
    }

    private fun pair(
        client: RtspClient,
        headers: Map<String, String>,
        password: String,
    ): HomeKitPairingCredentials {
        val setup = HomeKitPairSetup()
        val m2 = pairStart(client, headers, setup)
        return pairFinish(client, headers, setup, m2, password)
    }

    /** Pair-setup M1 -> M2. */
    private fun pairStart(
        client: RtspClient,
        headers: Map<String, String>,
        setup: HomeKitPairSetup,
    ): ByteArray {
        log("[AP2] Pair-setup M1 -> M2")
        return checked(
            client.sendRequest(
                "POST",
                "/pair-setup",
                headers + pairingHeaders,
                rawBody = setup.start(),
            ),
            "pair-setup M2",
        ).rawBody
    }

    /** Pair-setup M3 -> M6 with the password or displayed code. */
    private fun pairFinish(
        client: RtspClient,
        headers: Map<String, String>,
        setup: HomeKitPairSetup,
        m2: ByteArray,
        password: String,
    ): HomeKitPairingCredentials {
        log("[AP2] Pair-setup M3 -> M4")
        val m4 = checked(
            client.sendRequest(
                "POST",
                "/pair-setup",
                headers + pairingHeaders,
                rawBody = setup.continueWithPassword(m2, password),
            ),
            "pair-setup M4",
        )
        val m5 = setup.continueAfterProof(m4.rawBody)
            ?: throw AirPlay2ConnectionException("Receiver unexpectedly selected transient pairing")
        log("[AP2] Password proof accepted; registering Lampan (M5 -> M6)")
        val m6 = checked(
            client.sendRequest(
                "POST",
                "/pair-setup",
                headers + pairingHeaders,
                rawBody = m5,
            ),
            "pair-setup M6",
        )
        return setup.finish(m6.rawBody).also {
            log("[AP2] Receiver registration and identity signature accepted")
        }
    }

    private fun checked(response: RtspResponse, step: String): RtspResponse {
        if (response.code !in 200..299) throw AirPlay2RtspStatusException(step, response.code)
        return response
    }

    private data class SessionIdentity(
        val clientInstance: String,
        val deviceId: String,
        val activeRemote: String,
    ) {
        fun commonHeaders(hkp: String = "3"): Map<String, String> = mapOf(
            "User-Agent" to "AirPlay/550.10",
            "X-Apple-HKP" to hkp,
            "X-Apple-Client-Name" to "Lampan",
            "X-Apple-Device-ID" to deviceId,
            "DACP-ID" to clientInstance,
            "Client-Instance" to clientInstance,
            "Active-Remote" to activeRemote,
        )

        companion object {
            fun create(): SessionIdentity {
                val random = SecureRandom()
                val bytes = ByteArray(8).also(random::nextBytes)
                val instance = bytes.joinToString("") { "%02X".format(it) }
                val device = bytes.copyOfRange(2, bytes.size)
                    .also { it[0] = (it[0].toInt() or 0x02).toByte() }
                    .joinToString(":") { "%02X".format(it) }
                val remote = random.nextInt(Int.MAX_VALUE).toString()
                return SessionIdentity(instance, device, remote)
            }
        }
    }

    private companion object {
        const val HOMEKIT_ERROR_AUTHENTICATION = 2
        const val HOMEKIT_ERROR_BACKOFF = 3
        const val HOMEKIT_ERROR_MAX_TRIES = 5

        /** Statuses receivers use to refuse a pairing or credentials (470: Apple TV). */
        val ACCESS_REJECTED_STATUSES = setOf(401, 403, 470)
        val pairingHeaders = mapOf(
            "Content-Type" to "application/octet-stream",
            "X-Apple-HKP" to "3",
        )
    }
}

open class AirPlay2ConnectionException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/** A pairing step answered with a non-2xx RTSP status. */
class AirPlay2RtspStatusException(val step: String, val code: Int) :
    AirPlay2ConnectionException("$step returned RTSP $code")

/**
 * The receiver refused Lampan's access: a saved pairing it no longer knows
 * (e.g. Lampan was removed from the TV), or a password it doesn't accept.
 */
class AirPlay2AccessRejectedException(val savedPairing: Boolean, cause: Throwable? = null) :
    AirPlay2ConnectionException(
        if (savedPairing) {
            "The receiver no longer accepts Lampan's saved pairing. " +
                "Select it and tap Show code on speaker or TV to pair again."
        } else {
            "The receiver didn't accept the password. " +
                "Enter it again, or tap Show code on speaker or TV."
        },
        cause,
    )

/** The receiver rejected the entered pairing code. */
class AirPlay2WrongCodeException(cause: Throwable? = null) :
    AirPlay2ConnectionException("That code didn't match", cause)

/** Preserve custom passwords, but canonicalize eight-digit HomeKit display codes. */
internal fun normalizePairingPassword(value: String): String {
    require(value.isNotEmpty()) { "Pairing password must not be empty" }
    val digits = value.filter(Char::isDigit)
    val codeCharactersOnly = value.all { it.isDigit() || it == ' ' || it == '-' }
    return if (codeCharactersOnly && digits.length == 8) {
        "${digits.substring(0, 3)}-${digits.substring(3, 5)}-${digits.substring(5)}"
    } else {
        value
    }
}

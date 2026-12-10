package com.egron.lampan.raop

/** Replies that mean the receiver wants credentials or pairing, not that auth-setup is missing. */
private val AUTH_REQUIRED_CODES = setOf(401, 403, 470)

/**
 * Whether the receiver may implement the optional AirPlay 1 `POST /auth-setup`.
 * Receivers that list their methods in `OPTIONS` without POST (e.g. shairport-sync)
 * are skipped; a missing `Public` header gives no signal, so auth-setup is tried.
 */
internal fun receiverMayImplementAuthSetup(options: RtspResponse): Boolean {
    val public = options.headers.entries
        .firstOrNull { it.key.equals("Public", ignoreCase = true) }
        ?.value ?: return true
    return public.split(',').any { it.trim().equals("POST", ignoreCase = true) }
}

/**
 * Whether the optional AirPlay 1 auth-setup returned a key to process.
 *
 * Auth-setup only selects the encryption mode, so any reply other than an
 * authentication demand falls back to classic RAOP. Receivers disagree on how
 * to reject it (404/405/501, shairport-sync 4.3.x's 500, ShairportQt's empty
 * 200); if classic RAOP is not accepted either, ANNOUNCE reports the failure.
 */
internal fun shouldUseRaopAuthSetupKey(response: RtspResponse): Boolean {
    return when {
        response.code in AUTH_REQUIRED_CODES -> error("AUTH-SETUP failed: ${response.code}")
        response.code != 200 -> false
        response.rawBody.isEmpty() -> false
        else -> true // Keep strict key parsing for nonempty replies.
    }
}

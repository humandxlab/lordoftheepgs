package com.lordoftheepgs.core.model

/** What to tell the viewer when the provider answers a live stream request with an HTTP error. */
object StreamRefusal {
    const val CONNECTION_LIMIT =
        "Your provider allows one stream at a time and it's in use. Close other apps using this login, then retry."

    /** Statuses providers send when the account's connection limit is reached (405 and 458 are common on IPTV panels). */
    private val LIMIT_STATUSES = setOf(405, 429, 458, 509)

    fun isConnectionLimit(httpStatus: Int?): Boolean = httpStatus in LIMIT_STATUSES

    /** A viewer-facing message for [httpStatus], or null to fall back to the generic "Couldn't play" text. */
    fun message(httpStatus: Int?): String? = when {
        isConnectionLimit(httpStatus) -> CONNECTION_LIMIT
        httpStatus == 401 || httpStatus == 403 -> "Your provider refused this channel. Check that your subscription is active, then retry."
        httpStatus == 404 -> "Your provider says this channel isn't available right now."
        httpStatus != null && httpStatus >= 500 -> "Your provider's server had a problem. Retry in a moment."
        else -> null
    }
}

package com.lordoftheepgs.core.model

import java.security.MessageDigest
import java.security.SecureRandom

enum class BufferSize { Small, Normal, Large }
enum class ClockFormat { Hours12, Hours24 }
enum class LogoStyle { Plain, LightPlate, Inverted, Auto }
enum class OpenOn { TvGuide, LastChannel }

/** What a remote button does. [None] leaves the button at its default behaviour. */
enum class RemoteAction { ChannelUp, ChannelDown, Guide, LastChannel, Favorites, Search, Record, Multiview, None }

/** Parental PIN as stored: random salt plus SHA-256 of salt and PIN, both hex. The PIN itself is never kept. */
data class ParentalLock(val saltHex: String, val hashHex: String) {
    fun verify(pin: String): Boolean {
        val salt = fromHex(saltHex) ?: return false
        return MessageDigest.isEqual(digest(salt, pin).toByteArray(), hashHex.lowercase().toByteArray())
    }

    companion object {
        const val PIN_LENGTH = 4

        fun isValidPin(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

        fun create(pin: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): ParentalLock {
            require(isValidPin(pin)) { "PIN must be $PIN_LENGTH digits" }
            return ParentalLock(toHex(salt), digest(salt, pin))
        }

        private fun digest(salt: ByteArray, pin: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(salt)
            md.update(pin.toByteArray(Charsets.UTF_8))
            return toHex(md.digest())
        }

        private fun toHex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

        private fun fromHex(s: String): ByteArray? {
            if (s.length % 2 != 0) return null
            return try {
                ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
            } catch (e: NumberFormatException) {
                null
            }
        }
    }
}

data class AppSettings(
    val refreshIntervalHours: Int = 24,
    val bufferSize: BufferSize = BufferSize.Normal,
    val clockFormat: ClockFormat = ClockFormat.Hours12,
    val guideHoursVisible: Int = 3,
    val showChannelNumbers: Boolean = true,
    val logoStyle: LogoStyle = LogoStyle.Auto,
    val startOnBoot: Boolean = false,
    val openOn: OpenOn = OpenOn.TvGuide,
    val parentalLock: ParentalLock? = null,
    val lockedGroups: Set<String> = emptySet(),
    val hideAdultContent: Boolean = false,
    val sleepTimerDefaultMinutes: Int = 60,
    val externalPlayerPackage: String? = null,
    val autoFrameRate: Boolean = false,
    val remoteMapping: Map<String, RemoteAction> = emptyMap(),
    val updateCheck: Boolean = true,
) {
    companion object {
        val REFRESH_CHOICES = listOf(6, 12, 24, 48)
        val GUIDE_HOURS_CHOICES = listOf(2, 3, 4, 6)
        val SLEEP_CHOICES = listOf(15, 30, 45, 60, 90, 120)

        /** Remote buttons that can be reassigned. */
        val REMAPPABLE_BUTTONS = listOf("Red", "Green", "Yellow", "Blue", "Channel up", "Channel down", "Menu", "Info")
    }
}

package com.lordoftheepgs.core.model

import java.security.MessageDigest
import java.security.SecureRandom

enum class BufferSize { Small, Normal, Large }
enum class ClockFormat { Hours12, Hours24 }
enum class LogoStyle { Plain, LightPlate, Inverted, Auto }
enum class OpenOn { TvGuide, LastChannel }

/** Guide row size: Compact 44dp, Regular 52dp, Large 64dp. */
enum class GuideDensity { Compact, Regular, Large }

enum class DecoderMode { Auto, Hardware, Software }
enum class ResizeMode { Fit, Fill, Zoom, Stretch16x9, Stretch4x3 }
enum class AccentColor { Purple, Violet, Orchid, Indigo }

/** What a remote button does. [None] leaves the button at its default behaviour. */
enum class RemoteAction { ChannelUp, ChannelDown, Guide, LastChannel, Favorites, Search, Record, Multiview, Groups, ControlPanel, Settings, None }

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
    /** Channel logos in the guide and lists; off shows the channel's initials instead. */
    val showLogos: Boolean = true,
    val startOnBoot: Boolean = false,
    /** TiviMate opens straight into the last channel, full screen (DS, 10 Dec). */
    val openOn: OpenOn = OpenOn.LastChannel,
    val parentalLock: ParentalLock? = null,
    val lockedGroups: Set<String> = emptySet(),
    val hideAdultContent: Boolean = false,
    val sleepTimerDefaultMinutes: Int = 60,
    val externalPlayerPackage: String? = null,
    val autoFrameRate: Boolean = false,
    val remoteMapping: Map<String, RemoteAction> = emptyMap(),
    val updateCheck: Boolean = true,
    val decoder: DecoderMode = DecoderMode.Auto,
    val tunnelledPlayback: Boolean = false,
    /** ISO language code such as "en"; null follows the stream default. */
    val preferredAudioLanguage: String? = null,
    /** ISO language code; null means no preference. Subtitles only show when [subtitlesOn]. */
    val preferredSubtitleLanguage: String? = null,
    val subtitlesOn: Boolean = false,
    /** Pass AC3/DTS through to the receiver when the device reports support; off forces stereo/PCM decoding. */
    val surroundPassthrough: Boolean = true,
    val audioDelayMs: Int = 0,
    val resizeMode: ResizeMode = ResizeMode.Fit,
    val showStatsOverlay: Boolean = false,
    val bannerTimeoutSeconds: Int = 4,
    val panelOpacity: Float = 0.92f,
    /** Smallest text size by default (DS, 10 Dec): the middle size was too big on a TV. */
    val fontScale: Float = 0.9f,
    val accent: AccentColor = AccentColor.Purple,
    /** Colour theme id: purple, teal, contrast, blue, light, daylight or custom. */
    val theme: String = "purple",
    /** Custom theme colours as "#RRGGBB,#RRGGBB": background, then accent. */
    val customColors: String = "#0E0A16,#A78BFA",
    /** TiviMate leaves without asking; the prompt is a setting. */
    val confirmOnExit: Boolean = false,
    val longPressOkAction: RemoteAction = RemoteAction.None,
    /** The view the guide opens on. */
    val defaultView: DefaultGuideView = DefaultGuideView.All,
    /** Fold SD/HD/FHD/4K duplicates of a channel into one guide row. */
    val collapseQualityVariants: Boolean = true,
    val guideDensity: GuideDensity = GuideDensity.Compact,
    /** Small live picture in the top left of the TV Guide, playing the current channel. */
    val guidePreview: Boolean = true,
    /** With the preview on, OK on a live programme plays it in the preview first; OK again goes full screen. */
    val guideOkPreviewsFirst: Boolean = true,
    /** Quick captions toggle state (Down twice, or the CC key). Wins over [subtitlesOn] when set. */
    val captionsOn: Boolean = false,
    /** ISO language for captions, e.g. "en"; null falls back to [preferredSubtitleLanguage]. */
    val captionLanguage: String? = null,
    /** Prefer audio tracks that describe the video (audio description). */
    val preferDescribedAudio: Boolean = false,
) {
    companion object {
        val REFRESH_CHOICES = listOf(6, 12, 24, 48)
        val GUIDE_HOURS_CHOICES = listOf(2, 3, 4, 6)
        val BANNER_SECONDS_RANGE = 2..10
        const val PANEL_OPACITY_MIN = 0.6f
        const val PANEL_OPACITY_MAX = 1.0f
        const val AUDIO_DELAY_MIN = -500
        const val AUDIO_DELAY_MAX = 500
        val FONT_SCALE_CHOICES = listOf(0.9f, 1.0f, 1.15f, 1.3f, 1.5f)
        val SLEEP_CHOICES = listOf(15, 30, 45, 60, 90, 120)

        /** Remote buttons that can be reassigned. */
        val REMAPPABLE_BUTTONS = listOf("Red", "Green", "Yellow", "Blue", "Channel up", "Channel down", "Menu", "Info")
    }
}

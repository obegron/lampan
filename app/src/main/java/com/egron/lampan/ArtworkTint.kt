package com.egron.lampan

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Turns an artwork colour into a background tint that suits the theme.
 *
 * Only the hue survives as is. Lightness and saturation are clamped so a
 * bright cover never produces a bright background in dark mode, and a dark
 * cover never produces a murky one in light mode. Text keeps the theme's
 * own colours, so the clamps are what guarantee contrast.
 */
internal object ArtworkTint {
    const val DARK_MIN_LIGHTNESS = 0.10f
    const val DARK_MAX_LIGHTNESS = 0.18f
    const val DARK_MAX_SATURATION = 0.45f
    const val LIGHT_MIN_LIGHTNESS = 0.88f
    const val LIGHT_MAX_LIGHTNESS = 0.94f
    const val LIGHT_MAX_SATURATION = 0.35f
    private const val MIN_SATURATION = 0.08f
    private const val MIN_SEED_LIGHTNESS = 0.06f
    private const val MAX_SEED_LIGHTNESS = 0.96f

    /** Returns the tint as ARGB, or null when the seed is too grey to carry a hue. */
    fun from(seedArgb: Int, dark: Boolean): Int? {
        val (hue, saturation, lightness) = toHsl(seedArgb)
        if (saturation < MIN_SATURATION ||
            lightness < MIN_SEED_LIGHTNESS ||
            lightness > MAX_SEED_LIGHTNESS
        ) {
            return null
        }
        return if (dark) {
            fromHsl(
                hue,
                minOf(saturation, DARK_MAX_SATURATION),
                DARK_MIN_LIGHTNESS + (DARK_MAX_LIGHTNESS - DARK_MIN_LIGHTNESS) * lightness,
            )
        } else {
            fromHsl(
                hue,
                minOf(saturation, LIGHT_MAX_SATURATION),
                LIGHT_MIN_LIGHTNESS + (LIGHT_MAX_LIGHTNESS - LIGHT_MIN_LIGHTNESS) * lightness,
            )
        }
    }

    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = (argb shr 16 and 0xFF) / 255f
        val g = (argb shr 8 and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val lightness = (max + min) / 2f
        val delta = max - min
        if (delta == 0f) return Triple(0f, 0f, lightness)
        val saturation = delta / (1f - abs(2f * lightness - 1f))
        val hue = when (max) {
            r -> 60f * (((g - b) / delta).mod(6f))
            g -> 60f * ((b - r) / delta + 2f)
            else -> 60f * ((r - g) / delta + 4f)
        }
        return Triple(hue, saturation.coerceIn(0f, 1f), lightness)
    }

    fun fromHsl(hue: Float, saturation: Float, lightness: Float): Int {
        val chroma = (1f - abs(2f * lightness - 1f)) * saturation
        val x = chroma * (1f - abs((hue / 60f).mod(2f) - 1f))
        val m = lightness - chroma / 2f
        val (r, g, b) = when {
            hue < 60f -> Triple(chroma, x, 0f)
            hue < 120f -> Triple(x, chroma, 0f)
            hue < 180f -> Triple(0f, chroma, x)
            hue < 240f -> Triple(0f, x, chroma)
            hue < 300f -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        fun channel(value: Float) = ((value + m) * 255f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }
}

/** Decoded artwork plus the colour picked from it for tinting. */
internal data class Artwork(val image: ImageBitmap?, val seedArgb: Int?)

/** Decodes [jpeg] off the main thread. The monitor reuses one array per track, so this reruns only on track changes. */
@Composable
internal fun rememberArtwork(jpeg: ByteArray?): State<Artwork> =
    produceState(Artwork(null, null), jpeg) {
        value = if (jpeg == null) {
            Artwork(null, null)
        } else {
            withContext(Dispatchers.Default) {
                val bitmap = runCatching {
                    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                }.getOrNull()
                if (bitmap == null) {
                    Artwork(null, null)
                } else {
                    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                    // Muted swatches carry the mood of a cover without its loudest accent.
                    val seed = (palette.mutedSwatch ?: palette.darkMutedSwatch
                        ?: palette.lightMutedSwatch ?: palette.dominantSwatch)?.rgb
                    Artwork(bitmap.asImageBitmap(), seed)
                }
            }
        }
    }

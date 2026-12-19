package com.egron.lampan

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ArtworkTintTest {
    // Loud and awkward cover colours, plus the logo's lamp yellow.
    private val seeds = listOf(
        0xFFFFFF00.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(),
        0xFFFF00FF.toInt(), 0xFF00FFFF.toInt(), 0xFFFFD166.toInt(), 0xFF3DD8C7.toInt(),
        0xFF0F766E.toInt(), 0xFF402010.toInt(), 0xFFF4C2C2.toInt(), 0xFF7A1FA2.toInt(),
    )

    // Kept in step with LampanDarkColors / LampanLightColors in Theme.kt.
    private val darkText = listOf(0xFFE4E1DC.toInt(), 0xFFB3C0BA.toInt())
    private val lightText = listOf(0xFF1D1B17.toInt(), 0xFF4D443C.toInt())

    @Test fun darkTintsStayDeep() {
        seeds.forEach { seed ->
            val tint = requireNotNull(ArtworkTint.from(seed, dark = true))
            val (_, saturation, lightness) = ArtworkTint.toHsl(tint)
            assertTrue("lightness $lightness for ${hex(seed)}", lightness <= ArtworkTint.DARK_MAX_LIGHTNESS + 0.01f)
            assertTrue("saturation $saturation for ${hex(seed)}", saturation <= ArtworkTint.DARK_MAX_SATURATION + 0.03f)
        }
    }

    @Test fun lightTintsStayPale() {
        seeds.forEach { seed ->
            val tint = requireNotNull(ArtworkTint.from(seed, dark = false))
            val (_, _, lightness) = ArtworkTint.toHsl(tint)
            assertTrue("lightness $lightness for ${hex(seed)}", lightness >= ArtworkTint.LIGHT_MIN_LIGHTNESS - 0.01f)
        }
    }

    @Test fun themeTextKeepsContrastOnEveryTint() {
        seeds.forEach { seed ->
            val dark = requireNotNull(ArtworkTint.from(seed, dark = true))
            darkText.forEach { text ->
                val ratio = contrast(text, dark)
                assertTrue("dark ${hex(seed)} ratio $ratio", ratio >= 4.5)
            }
            val light = requireNotNull(ArtworkTint.from(seed, dark = false))
            lightText.forEach { text ->
                val ratio = contrast(text, light)
                assertTrue("light ${hex(seed)} ratio $ratio", ratio >= 4.5)
            }
        }
    }

    @Test fun greyCoversFallBackToTheTheme() {
        listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF808080.toInt(), 0xFF050100.toInt())
            .forEach { seed ->
                assertNull(hex(seed), ArtworkTint.from(seed, dark = true))
                assertNull(hex(seed), ArtworkTint.from(seed, dark = false))
            }
    }

    @Test fun hueSurvivesTheRoundTrip() {
        val (hue, _, _) = ArtworkTint.toHsl(requireNotNull(ArtworkTint.from(0xFFFF0000.toInt(), dark = true)))
        assertTrue("hue $hue", hue < 5f || hue > 355f)
    }

    private fun hex(argb: Int) = "#%06X".format(argb and 0xFFFFFF)

    private fun luminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = (argb shr shift and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}

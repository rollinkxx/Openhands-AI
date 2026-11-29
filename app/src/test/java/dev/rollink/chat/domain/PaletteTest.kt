package dev.rollink.chat.domain

import androidx.compose.ui.graphics.Color
import dev.rollink.chat.ui.DarkPalette
import dev.rollink.chat.ui.LightPalette
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A divider that is lighter than the row background is invisible, which is what happened
 * in 0.3.5 (#E9EDEF on the beige #EFEAE2 list). Contrast is measurable, so it is tested.
 */
class PaletteTest {

    @Test
    fun `the list divider is visibly different from the row background`() {
        listOf("light" to LightPalette, "dark" to DarkPalette).forEach { (name, palette) ->
            val ratio = contrast(palette.divider, palette.background)
            assertTrue("$name divider contrast is only %.2f:1".format(ratio), ratio >= 1.25)
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    @Test
    fun `brand gradient text meets WCAG AA at both ends`() {
        listOf("light" to LightPalette, "dark" to DarkPalette).forEach { (name, palette) ->
            listOf("brand" to palette.brand, "brandDeep" to palette.brandDeep).forEach { (surface, color) ->
                val ratio = contrast(palette.textOnBrand, color)
                assertTrue(
                    "$name textOnBrand on $surface is only %.2f:1".format(ratio),
                    ratio >= 4.5,
                )
            }
        }
    }

    @Test
    fun `secondary text meets WCAG AA on every chat surface`() {
        val surfaces = listOf(
            "background" to { p: dev.rollink.chat.ui.Palette -> p.background },
            "bubbleIn" to { p: dev.rollink.chat.ui.Palette -> p.bubbleIn },
            "bubbleOut" to { p: dev.rollink.chat.ui.Palette -> p.bubbleOut },
        )
        listOf("light" to LightPalette, "dark" to DarkPalette).forEach { (name, palette) ->
            surfaces.forEach { (surface, color) ->
                val ratio = contrast(palette.textSecondary, color(palette))
                assertTrue(
                    "$name textSecondary on $surface is only %.2f:1".format(ratio),
                    ratio >= 4.5,
                )
            }
        }
    }
}

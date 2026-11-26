package dev.rollink.chat.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationColorsTest {

    @Test
    fun `the same conversation always gets the same color`() {
        assertEquals(conversationColor("c-1"), conversationColor("c-1"))
        assertEquals(conversationColor("C-1"), conversationColor("c-1"))
    }

    @Test
    fun `different conversations can be distinguished`() {
        val colors = (1..8).map { conversationColor("c-$it") }.toSet()
        assertTrue("expected more than one color, got $colors", colors.size > 1)
    }

    @Test
    fun `avatar colors keep white initials readable`() {
        (1..32).forEach { index ->
            val color = conversationColor("conversation-$index")
            val ratio = contrast(color, Color.White)
            assertTrue("contrast for conversation-$index is only %.2f:1".format(ratio), ratio >= 4.5)
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}

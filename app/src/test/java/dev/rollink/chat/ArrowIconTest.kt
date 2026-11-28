package dev.rollink.chat

import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #28: the scroll-to-bottom button showed a right-pointing arrow. The drawable is the only
 * place the direction is decided (nothing rotates it), so the vector itself is checked: the
 * shape is symmetric about the vertical centre line and has a single tip at the bottom.
 */
class ArrowIconTest {

    private val viewport = 24.0
    private val tolerance = 0.05

    private val pathData: String by lazy {
        val file = File("src/main/res/drawable/ic_arrow_down.xml")
        assertTrue("arrow drawable not found at ${file.absolutePath}", file.isFile)
        val xml = file.readText()
        val match = Regex("""android:pathData="([^"]+)"""").find(xml)
        assertTrue("pathData missing from ic_arrow_down.xml", match != null)
        match!!.groupValues[1]
    }

    @Test
    fun `the scroll to bottom arrow points down`() {
        val points = parsePath(pathData)
        assertTrue("could not parse the path: $pathData", points.size >= 8)

        // Left/right arrows are symmetric about a horizontal axis, never a vertical one.
        assertTrue(
            "the icon is not symmetric about the vertical axis, so it does not point down: $pathData",
            symmetricAboutVerticalAxis(points),
        )

        // An up arrow has a flat bottom (two lowest points); a down arrow has one tip.
        val lowest = points.maxOf { it.second }
        val tips = points.filter { abs(it.second - lowest) < tolerance }
        assertEquals("a down arrow has exactly one tip: $pathData", 1, tips.size)
        assertTrue("the tip must sit at the bottom, was ${tips.first().second}", lowest >= viewport - 5)
        assertTrue(
            "the tip must be centred, was x=${tips.first().first}",
            abs(tips.first().first - viewport / 2) < 1.0,
        )
    }

    private fun symmetricAboutVerticalAxis(points: List<Pair<Double, Double>>): Boolean = points.all { (x, y) ->
        points.any { (otherX, otherY) ->
            abs(otherY - y) < tolerance && abs((viewport - x) - otherX) < tolerance
        }
    }

    /**
     * Only the commands a hand-written material icon needs. A path grammar is a switch by
     * nature, so the branch count is expected here.
     */
    @Suppress("CyclomaticComplexMethod")
    private fun parsePath(data: String): List<Pair<Double, Double>> {
        val points = mutableListOf<Pair<Double, Double>>()
        var x = 0.0
        var y = 0.0
        Regex("([MmLlHhVvZz])([^MmLlHhVvZz]*)").findAll(data).forEach { match ->
            val command = match.groupValues[1].first()
            val numbers = Regex("-?\\d*\\.?\\d+")
                .findAll(match.groupValues[2])
                .map { it.value.toDouble() }
                .toList()
            when (command) {
                'M', 'L' -> numbers.chunked(2).forEach { pair ->
                    x = pair[0]
                    y = pair[1]
                    points += x to y
                }
                'l' -> numbers.chunked(2).forEach { pair ->
                    x += pair[0]
                    y += pair[1]
                    points += x to y
                }
                'H' -> numbers.forEach { value ->
                    x = value
                    points += x to y
                }
                'h' -> numbers.forEach { value ->
                    x += value
                    points += x to y
                }
                'V' -> numbers.forEach { value ->
                    y = value
                    points += x to y
                }
                'v' -> numbers.forEach { value ->
                    y += value
                    points += x to y
                }
                else -> Unit
            }
        }
        return points
    }
}

package com.markscene.app.domain

import java.time.LocalDate
import java.util.Locale

/**
 * 필름 카메라가 사진 구석에 찍던 날짜 도장. 일곱 획으로 숫자를 그린다.
 *
 * 화면과 공유 그림이 같은 모양을 쓰도록 좌표만 만든다. 글자 높이를 1로 보며 y 는 아래로 는다.
 */
object Stamp {
    private const val WIDTH = 0.52f
    private const val ADVANCE = 0.72f
    private const val T = 0.13f
    private const val GAP = 0.018f

    /** [strokes] 는 x, y 가 번갈아 놓인 다각형들. */
    class Glyphs(val strokes: List<FloatArray>, val width: Float)

    fun dateText(date: LocalDate): String =
        String.format(Locale.ROOT, "'%02d %2d %2d", date.year % 100, date.monthValue, date.dayOfMonth)

    private val SEGMENTS = mapOf(
        '0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc",
        '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg"
    )

    fun glyphs(text: String): Glyphs {
        val strokes = mutableListOf<FloatArray>()
        var x = 0f
        var end = 0f
        for (c in text) {
            when (c) {
                ' ' -> x += ADVANCE * 0.5f
                '\'' -> {
                    strokes += floatArrayOf(x + T * 0.4f, 0f, x + T * 1.4f, 0f, x + T * 0.9f, 0.24f, x, 0.24f)
                    end = x + T * 1.4f
                    x += T * 2.4f
                }
                else -> {
                    SEGMENTS[c]?.forEach { strokes.add(segment(it, x)) }
                    end = x + WIDTH
                    x += ADVANCE
                }
            }
        }
        return Glyphs(strokes, end)
    }

    private fun segment(name: Char, x: Float): FloatArray = when (name) {
        'a' -> bar(x, T / 2)
        'g' -> bar(x, 0.5f)
        'd' -> bar(x, 1f - T / 2)
        'f' -> post(x + T / 2, T / 2, 0.5f)
        'b' -> post(x + WIDTH - T / 2, T / 2, 0.5f)
        'e' -> post(x + T / 2, 0.5f, 1f - T / 2)
        else -> post(x + WIDTH - T / 2, 0.5f, 1f - T / 2)
    }

    private fun bar(x: Float, y: Float): FloatArray {
        val l = x + T / 2 + GAP
        val r = x + WIDTH - T / 2 - GAP
        val h = T / 2
        return floatArrayOf(l, y, l + h, y - h, r - h, y - h, r, y, r - h, y + h, l + h, y + h)
    }

    private fun post(x: Float, top: Float, bottom: Float): FloatArray {
        val t = top + GAP
        val b = bottom - GAP
        val h = T / 2
        return floatArrayOf(x, t, x + h, t + h, x + h, b - h, x, b, x - h, b - h, x - h, t + h)
    }
}

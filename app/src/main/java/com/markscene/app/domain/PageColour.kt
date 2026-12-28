package com.markscene.app.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 지면 색을 그날의 대표 사진에서 고른다.
 *
 * 사진에서는 색상과 진하기만 가져오고 밝기는 앱이 정한다. 그래서 어떤 사진이 와도 글씨가 읽힌다.
 */
object PageColour {
    /** 사진이 없는 날의 색. 인화지 봉투 같은 푸른 회색. */
    const val NEUTRAL: Int = 0xFF6F8C99.toInt()
    private const val BUCKETS = 24

    data class Sheet(val paper: Int, val ink: Int, val quiet: Int, val raised: Int)

    /** 작게 줄인 사진의 픽셀(ARGB)에서 가장 넓게 퍼진 색을 고른다. */
    fun pick(pixels: IntArray): Int {
        if (pixels.isEmpty()) return NEUTRAL
        val weight = FloatArray(BUCKETS)
        val richness = FloatArray(BUCKETS)
        for (p in pixels) {
            val (h, s, l) = toHsl(p)
            // 아주 어둡거나 밝은 곳은 색이 흐려 잘못 고르기 쉽다.
            val w = s * (1f - abs(2 * l - 1))
            if (w < 0.03f) continue
            val b = (h / 360f * BUCKETS).toInt() % BUCKETS
            weight[b] += w
            richness[b] += w * s
        }
        if (weight.sum() / pixels.size < 0.02f) return NEUTRAL
        val top = weight.indices.filter { weight[it] > 0f }.maxByOrNull { b ->
            weight[b] + 0.5f * (weight[(b + 1) % BUCKETS] + weight[(b + BUCKETS - 1) % BUCKETS])
        } ?: return NEUTRAL
        return hsl((top + 0.5f) * 360f / BUCKETS, (richness[top] / weight[top]).coerceIn(0.12f, 0.7f), 0.5f)
    }

    fun sheet(seed: Int, dark: Boolean): Sheet {
        val (h, s, _) = toHsl(seed)
        return if (dark) {
            Sheet(
                paper = hsl(h, s * 0.45f, 0.11f),
                ink = hsl(h, s * 0.25f, 0.92f),
                quiet = hsl(h, s * 0.25f, 0.68f),
                raised = hsl(h, s * 0.4f, 0.18f)
            )
        } else {
            Sheet(
                paper = hsl(h, s * 0.75f, 0.86f),
                ink = hsl(h, s * 0.6f, 0.11f),
                quiet = hsl(h, s * 0.5f, 0.29f),
                raised = hsl(h, s * 0.7f, 0.93f)
            )
        }
    }

    /** WCAG 명도 대비. */
    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    private fun luminance(c: Int): Double {
        fun part(v: Int): Double {
            val f = v / 255.0
            return if (f <= 0.03928) f / 12.92 else ((f + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * part((c shr 16) and 255) + 0.7152 * part((c shr 8) and 255) + 0.0722 * part(c and 255)
    }

    private fun toHsl(c: Int): Triple<Float, Float, Float> {
        val r = ((c shr 16) and 255) / 255f
        val g = ((c shr 8) and 255) / 255f
        val b = (c and 255) / 255f
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        val l = (hi + lo) / 2
        val d = hi - lo
        if (d < 1e-4f) return Triple(0f, 0f, l)
        val s = (d / (1 - abs(2 * l - 1))).coerceIn(0f, 1f)
        val sector = when (hi) {
            r -> ((g - b) / d + 6) % 6
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        }
        return Triple(sector * 60, s, l)
    }

    private fun hsl(h: Float, s: Float, l: Float): Int {
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs(h / 60 % 2 - 1))
        val m = l - c / 2
        val (r, g, b) = when ((h / 60).toInt() % 6) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun v(f: Float) = ((f + m) * 255).roundToInt().coerceIn(0, 255)
        return (255 shl 24) or (v(r) shl 16) or (v(g) shl 8) or v(b)
    }
}

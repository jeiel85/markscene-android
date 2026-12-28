package com.markscene.app.domain

import kotlin.math.abs

/** 지면에 놓을 사진 한 장의 모양. [aspect] 는 가로 ÷ 세로. */
data class Shape(val aspect: Float, val hasCaption: Boolean = false)

/** 지면의 한 줄. 숫자는 사진 목록에서의 순서다. */
sealed interface Block {
    /** 지면 맨 위, 화면 끝까지 닿는 사진. */
    data class Hero(val index: Int) : Block

    /** 한 줄을 혼자 차지하는 가로 사진. */
    data class Full(val index: Int) : Block

    /** 한쪽으로 붙인 세로 사진. 남는 자리에 글이 들어간다. */
    data class Side(val index: Int, val atEnd: Boolean) : Block

    /** 높이를 맞춰 나란히 놓은 두세 장. 자르지 않는다. */
    data class Strip(val indices: List<Int>) : Block
}

/**
 * 하루치 사진을 지면으로 짠다.
 *
 * 대표 사진을 맨 위에 두고, 나머지는 찍은 순서를 지키면서 한 줄에 1~3장씩 나눈다. 줄 높이가
 * 알맞고 같은 모양이 이어지지 않는 나눔을 고른다. 같은 사진이면 언제나 같은 지면이 나온다.
 */
object PageLayout {

    /** 줄 높이의 목표(지면 너비를 1로 볼 때). */
    private const val TARGET = 0.62f
    private const val LANDSCAPE = 1.15f
    private const val MAX_ROW = 3

    fun plan(shapes: List<Shape>, cover: Int = 0): List<Block> {
        if (shapes.isEmpty()) return emptyList()
        val hero = cover.coerceIn(shapes.indices)
        val rest = shapes.indices.filter { it != hero }

        val blocks = mutableListOf<Block>(Block.Hero(hero))
        var at = 0
        var sideAtEnd = false
        for (size in split(rest.map { shapes[it] })) {
            val row = rest.subList(at, at + size).toList()
            at += size
            blocks += when {
                size > 1 -> Block.Strip(row)
                shapes[row[0]].aspect >= LANDSCAPE -> Block.Full(row[0])
                else -> Block.Side(row[0], sideAtEnd).also { sideAtEnd = !sideAtEnd }
            }
        }
        return blocks
    }

    /** 앞에서부터 몇 장씩 묶을지 정한다(전체 비용이 가장 작은 나눔). */
    private fun split(shapes: List<Shape>): List<Int> {
        val n = shapes.size
        // best[i][p] = i번째부터 끝까지의 최소 비용. p 는 바로 앞 줄의 장수.
        val best = Array(n + 1) { FloatArray(MAX_ROW + 1) }
        val pick = Array(n + 1) { IntArray(MAX_ROW + 1) }
        for (i in n - 1 downTo 0) {
            for (previous in 0..MAX_ROW) {
                best[i][previous] = Float.MAX_VALUE
                for (size in 1..minOf(MAX_ROW, n - i)) {
                    val repeat = if (size == previous) 0.3f else 0f
                    val cost = rowCost(shapes.subList(i, i + size)) + repeat + best[i + size][size]
                    if (cost < best[i][previous]) {
                        best[i][previous] = cost
                        pick[i][previous] = size
                    }
                }
            }
        }
        val sizes = mutableListOf<Int>()
        var i = 0
        while (i < n) {
            val size = pick[i][sizes.lastOrNull() ?: 0]
            sizes += size
            i += size
        }
        return sizes
    }

    private fun rowCost(row: List<Shape>): Float {
        val only = row.singleOrNull()
        if (only != null) {
            return when {
                only.aspect >= LANDSCAPE -> 0.2f + abs(1f / only.aspect - TARGET)
                // 세로 사진 옆자리는 글이 있어야 채워진다.
                only.hasCaption -> 0.25f
                else -> 0.7f
            }
        }
        val height = 1f / row.map { it.aspect }.sum()
        // 세 장이 나란하면 글 자리가 좁다.
        val cramped = if (row.size == 3) row.count { it.hasCaption } * 0.25f else 0f
        return abs(height - TARGET) * 1.6f + cramped
    }
}

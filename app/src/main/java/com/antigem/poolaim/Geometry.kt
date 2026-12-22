package com.antigem.poolaim

import kotlin.math.*

typealias Point = Pair<Float, Float>
typealias Rect = Quad<Float, Float, Float, Float>

data class Quad<A, B, C, D>(val left: A, val top: B, val right: C, val bottom: D) {
    fun width(): Float = (right as Float) - (left as Float)
    fun height(): Float = (bottom as Float) - (top as Float)
}

object Geometry {
    private const val _EPS = 1e-3f

    fun dist(a: Point, b: Point): Float {
        return hypot(a.first - b.first, a.second - b.second)
    }

    fun pocketCenters(rect: Rect): List<Point> {
        val left = rect.left
        val top = rect.top
        val right = rect.right
        val bottom = rect.bottom
        val mid = (left + right) / 2f
        return listOf(
            Pair(left, top),
            Pair(mid, top),
            Pair(right, top),
            Pair(left, bottom),
            Pair(mid, bottom),
            Pair(right, bottom)
        )
    }

    fun nearestPocket(pt: Point, rect: Rect): Pair<Point, Float> {
        val centers = pocketCenters(rect)
        var best = centers[0]
        var bestDist = dist(pt, best)
        for (c in centers) {
            val d = dist(pt, c)
            if (d < bestDist) {
                bestDist = d
                best = c
            }
        }
        return Pair(best, bestDist)
    }

    fun clampToRect(pt: Point, rect: Rect): Point {
        val x = min(max(pt.first, rect.left), rect.right)
        val y = min(max(pt.second, rect.top), rect.bottom)
        return Pair(x, y)
    }

    fun bankSegments(start: Point, direction: Point, rect: Rect, maxBanks: Int = 2): List<Pair<Point, Point>> {
        var vx = direction.first
        var vy = direction.second
        if (!vx.isFinite() || !vy.isFinite() || (vx == 0f && vy == 0f)) {
            return emptyList()
        }
        val left = rect.left
        val top = rect.top
        val right = rect.right
        val bottom = rect.bottom
        var cx = start.first
        var cy = start.second
        val segments = mutableListOf<Pair<Point, Point>>()

        for (i in 0 until max(0, maxBanks)) {
            val candidates = mutableListOf<Pair<Float, String>>()
            if (vx > 0f) {
                candidates.add(Pair((right - cx) / vx, "x"))
            } else if (vx < 0f) {
                candidates.add(Pair((left - cx) / vx, "x"))
            }
            if (vy > 0f) {
                candidates.add(Pair((bottom - cy) / vy, "y"))
            } else if (vy < 0f) {
                candidates.add(Pair((top - cy) / vy, "y"))
            }
            val valid = candidates.filter { it.first > _EPS }
            if (valid.isEmpty()) break
            val best = valid.minByOrNull { it.first } ?: break
            val t = best.first
            val axis = best.second
            val hit = Pair(cx + vx * t, cy + vy * t)
            segments.add(Pair(Pair(cx, cy), hit))
            if (axis == "x") {
                vx = -vx
            } else {
                vy = -vy
            }
            cx = hit.first
            cy = hit.second
        }
        return segments
    }

    fun unit(a: Point, b: Point): Point {
        val d = dist(a, b)
        return if (d < 1e-9f) Pair(0f, 0f) else Pair((b.first - a.first) / d, (b.second - a.second) / d)
    }

    fun ghostBall(obj: Point, pocket: Point, ballRadius: Float): Point {
        val (ux, uy) = unit(obj, pocket)
        return Pair(obj.first - ux * 2f * ballRadius, obj.second - uy * 2f * ballRadius)
    }

    fun angleBetween(a: Point, b: Point): Float {
        val na = hypot(a.first, a.second)
        val nb = hypot(b.first, b.second)
        if (na < 1e-9f || nb < 1e-9f) return 0f
        val cos = max(-1.0f, min(1.0f, (a.first * b.first + a.second * b.second) / (na * nb)))
        return Math.toDegrees(acos(cos).toDouble()).toFloat()
    }

    fun cutAngle(cue: Point, obj: Point, pocket: Point): Float {
        return angleBetween(Pair(obj.first - cue.first, obj.second - cue.second), Pair(pocket.first - obj.first, pocket.second - obj.second))
    }

    fun bestPocket(cue: Point, obj: Point, rect: Rect, ballRadius: Float, maxCut: Float = 80.0f): Pair<Int, Float>? {
        var best: Pair<Int, Float>? = null
        for ((i, pocket) in pocketCenters(rect).withIndex()) {
            if (dist(obj, pocket) <= 2f * ballRadius) continue
            val angle = cutAngle(cue, obj, pocket)
            if (angle > maxCut) continue
            if (best == null || angle < best.second) {
                best = Pair(i, angle)
            }
        }
        return best
    }

    fun pathLength(segments: List<Pair<Point, Point>>): Float {
        return segments.sumOf { dist(it.first, it.second).toDouble() }.toFloat()
    }

    fun difficulty(angle: Float, length: Float, tableWidth: Float): String {
        val score = angle / 90f * 0.7f + min(length / max(tableWidth, 1.0f), 1.5f) / 1.5f * 0.3f
        return when {
            score < 0.22f -> "Easy"
            score < 0.45f -> "Medium"
            score < 0.7f -> "Hard"
            else -> "Very hard"
        }
    }
}

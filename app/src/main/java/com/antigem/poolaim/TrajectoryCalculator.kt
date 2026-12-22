package com.antigem.poolaim

import kotlin.math.acos
import kotlin.math.min
import kotlin.math.max
import kotlin.math.PI

object TrajectoryCalculator {
    private const val MAX_CUT_ANGLE_DEG = 80f

    fun computeShotGuides(cueBall: Ball, objectBalls: List<Ball>, pockets: List<Pt>): List<ShotGuide> {
        if (pockets.isEmpty()) return emptyList()
        val ballDiameter = cueBall.radiusPx * 2f
        val guides = mutableListOf<ShotGuide>()
        for (obj in objectBalls) {
            for (pocket in pockets) {
                val travelDir = (pocket - obj.center).normalized()
                if (travelDir.length() < 0.01f) continue
                val ghost = obj.center - (travelDir * ballDiameter)
                val cueToGhost = (ghost - cueBall.center).normalized()
                val cutAngle = angleBetweenDeg(cueToGhost, travelDir)
                if (cutAngle <= MAX_CUT_ANGLE_DEG) {
                    guides.add(ShotGuide(obj, pocket, ghost, cutAngle))
                }
            }
        }
        return guides.sortedBy { it.cutAngleDeg }
    }

    private fun angleBetweenDeg(a: Pt, b: Pt): Float {
        val dot = (a.x * b.x + a.y * b.y).toDouble()
        val clamped = min(1.0, max(-1.0, dot))
        return (acos(clamped) * 180.0 / PI).toFloat()
    }
}

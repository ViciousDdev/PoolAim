package com.antigem.poolaim

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class BallDetector(
    private val gridStep: Int = 6,
    private val colorDiffThreshold: Int = 42,
    private val minBlobDiameterPx: Int = 10,
    private val maxBlobDiameterFraction: Float = 0.12f
) {
    fun detectBalls(bitmap: Bitmap): List<Ball> {
        val w = bitmap.width
        val h = bitmap.height
        val cols = w / gridStep
        val rows = h / gridStep
        if (cols < 4 || rows < 4) return emptyList()

        val grid = IntArray(cols * rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                grid[r * cols + c] = bitmap.getPixel(c * gridStep, r * gridStep)
            }
        }

        val tableColor = estimateDominantColor(grid)
        val visited = BooleanArray(cols * rows)
        val balls = mutableListOf<Ball>()
        val maxBlobDiameterPx = w * maxBlobDiameterFraction

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (visited[idx]) continue
                val color = grid[idx]
                if (!isForeground(color, tableColor)) {
                    visited[idx] = true
                    continue
                }
                val stack = ArrayDeque<Int>()
                stack.addLast(idx)
                visited[idx] = true
                var minC = c; var maxC = c; var minR = r; var maxR = r
                var sumR = 0L; var sumG = 0L; var sumB = 0L; var count = 0L

                while (stack.isNotEmpty()) {
                    val cur = stack.removeLast()
                    val cr = cur / cols
                    val cc = cur % cols
                    val curColor = grid[cur]
                    sumR += (curColor shr 16) and 0xFF
                    sumG += (curColor shr 8) and 0xFF
                    sumB += curColor and 0xFF
                    count++
                    minC = min(minC, cc); maxC = max(maxC, cc)
                    minR = min(minR, cr); maxR = max(maxR, cr)

                    val neighbors = intArrayOf(cur - 1, cur + 1, cur - cols, cur + cols)
                    for (n in neighbors) {
                        if (n < 0 || n >= grid.size) continue
                        val nr = n / cols
                        if (abs(nr - cr) > 1) continue
                        if (visited[n]) continue
                        if (isForeground(grid[n], tableColor)) {
                            visited[n] = true
                            stack.addLast(n)
                        } else {
                            visited[n] = true
                        }
                    }
                }

                val blobWpx = (maxC - minC + 1) * gridStep
                val blobHpx = (maxR - minR + 1) * gridStep
                val diameter = max(blobWpx, blobHpx).toFloat()
                val aspect = blobWpx.toFloat() / blobHpx.toFloat()

                val looksRound = aspect in 0.6f..1.6f
                val plausibleSize = diameter in minBlobDiameterPx.toFloat()..maxBlobDiameterPx

                if (looksRound && plausibleSize && count > 0) {
                    val avgR = (sumR / count).toInt()
                    val avgG = (sumG / count).toInt()
                    val avgB = (sumB / count).toInt()
                    val centerX = (minC + maxC) / 2f * gridStep + gridStep / 2f
                    val centerY = (minR + maxR) / 2f * gridStep + gridStep / 2f
                    val isCue = isNearWhite(avgR, avgG, avgB)
                    balls.add(Ball(Pt(centerX, centerY), diameter / 2f, isCue))
                }
            }
        }
        return balls
    }

    private fun isForeground(color: Int, tableColor: Int): Boolean {
        val dr = ((color shr 16) and 0xFF) - ((tableColor shr 16) and 0xFF)
        val dg = ((color shr 8) and 0xFF) - ((tableColor shr 8) and 0xFF)
        val db = (color and 0xFF) - (tableColor and 0xFF)
        val dist = sqrt((dr * dr + dg * dg + db * db).toDouble())
        return dist > colorDiffThreshold
    }

    private fun isNearWhite(r: Int, g: Int, b: Int): Boolean {
        return r > 190 && g > 190 && b > 190
    }

    private fun estimateDominantColor(grid: IntArray): Int {
        val buckets = HashMap<Int, Int>()
        val bucketSize = 16
        for (color in grid) {
            val r = ((color shr 16) and 0xFF) / bucketSize * bucketSize
            val g = ((color shr 8) and 0xFF) / bucketSize * bucketSize
            val b = (color and 0xFF) / bucketSize * bucketSize
            val key = (r shl 16) or (g shl 8) or b
            buckets[key] = (buckets[key] ?: 0) + 1
        }
        return buckets.maxByOrNull { it.value }?.key ?: 0x228B22
    }
}

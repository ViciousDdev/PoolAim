package com.antigem.poolaim

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class PoolOverlayView(
    context: Context,
    private val onMinimize: () -> Unit,
    private val onLockChanged: (Boolean) -> Unit = {}
) : View(context) {

    enum class AppMode { HOME, PLAYING, EDITING }
    var currentMode = AppMode.HOME

    companion object {
        val DEFAULT_TABLE = Quad(100f, 100f, 1100f, 600f)
    }

    private val flags = mutableMapOf(
        "lines" to true,
        "single" to true,
        "bank" to true,
        "double_bank" to true,
        "ghost" to true,
        "hud" to true,
        "animate" to true,
        "snap" to true
    )

    var showHelp = false
    var showMenu = false
    var lineThickness = 4f
    var windowOpacity = 0.95f
    var colorUniversal = Color.WHITE

    private var tableRect = DEFAULT_TABLE
    private var p1 = Point(300f, 350f)
    private var p2 = Point(800f, 350f)
    private var marker = Point(550f, 350f)
    private var lastTarget = "p2"

    private var carrying: String? = null
    private var carryOffset = Point(0f, 0f)
    private var draggingHandle: Any? = null
    private var snapActive = false
    private var snapEndpoint: Point? = null

    private val cornerRadius = 24f
    private val pocketRadius = 24f
    private val handleRadius = 24f
    private val gripSize = 36f
    private val snapThresh = 35f

    private var t0 = System.currentTimeMillis()
    private val handler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            if (flags["animate"] == true) {
                invalidate()
                handler.postDelayed(this, 33)
            }
        }
    }

    private val toasts = mutableListOf<Pair<String, Long>>()

    init {
        isFocusableInTouchMode = true
        startAnimationLoop()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && tableRect == DEFAULT_TABLE) {
            autoFitTable(w.toFloat(), h.toFloat())
        }
    }

    private fun startAnimationLoop() {
        handler.removeCallbacks(animRunnable)
        if (flags["animate"] == true) {
            handler.post(animRunnable)
        }
    }

    val ballRadius: Float
        get() = tableRect.width() * 0.0125f

    private val t: Float
        get() = (System.currentTimeMillis() - t0) / 1000f

    fun autoFitTable(sw: Float = width.toFloat(), sh: Float = height.toFloat()) {
        if (sw <= 0f || sh <= 0f) return
        val tw = sw * 0.85f
        val th = tw * 0.52f
        val left = (sw - tw) / 2f
        val top = (sh - th) / 2f + 20f
        tableRect = Quad(left, top, left + tw, top + th)
        p1 = Point(left + tw * 0.25f, top + th * 0.5f)
        p2 = Point(left + tw * 0.75f, top + th * 0.5f)
        marker = Point(left + tw * 0.5f, top + th * 0.5f)
        toast("Table auto-fitted to screen ✔")
        invalidate()
    }

    fun toast(text: String) {
        toasts.add(Pair(text, System.currentTimeMillis()))
        if (toasts.size > 3) toasts.removeAt(0)
        invalidate()
        handler.postDelayed({ invalidate() }, 2100)
    }

    fun setFlag(name: String, value: Boolean, notify: Boolean = false) {
        flags[name] = value
        if (name == "animate") startAnimationLoop()
        if (notify) {
            val label = when(name) {
                "lines" -> "Pocket lines"
                "single" -> "Aim line"
                "bank" -> "Bank shot"
                "double_bank" -> "Double bank"
                "ghost" -> "Ghost ball"
                "hud" -> "HUD"
                "animate" -> "Animations"
                "snap" -> "Snap"
                else -> name
            }
            toast("$label: ${if (value) "ON" else "OFF"}")
        }
        invalidate()
    }

    fun cycleMode() {
        currentMode = when (currentMode) {
            AppMode.HOME -> AppMode.PLAYING
            AppMode.PLAYING -> AppMode.EDITING
            AppMode.EDITING -> AppMode.HOME
        }
        val msg = when (currentMode) {
            AppMode.HOME -> "Mode: Home 🏠 (Paused)"
            AppMode.PLAYING -> "Mode: Playing 🔒 (Aiming active)"
            AppMode.EDITING -> "Mode: Editing 🔓 (Table editable)"
        }
        toast(msg)
        onLockChanged(currentMode == AppMode.PLAYING)
        invalidate()
    }

    private fun rgba(alpha: Int): Int {
        val r = Color.red(colorUniversal)
        val g = Color.green(colorUniversal)
        val b = Color.blue(colorUniversal)
        return Color.argb(alpha, r, g, b)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (currentMode == AppMode.HOME) {
            if (flags["hud"] == true) {
                paintHud(canvas, null, emptyList(), false)
            }
            paintToasts(canvas)
            paintMenuButton(canvas)
            if (showMenu) {
                paintSettingsMenu(canvas)
            }
            return
        }

        val thick = lineThickness

        val borderPaint = Paint().apply {
            color = Color.WHITE
            strokeWidth = 3.5f
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val mainPaint = Paint().apply {
            color = colorUniversal
            strokeWidth = thick
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
        }

        // Table outline
        val rectF = RectF(tableRect.left, tableRect.top, tableRect.right, tableRect.bottom)
        canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, borderPaint)

        // Pockets
        val pockets = Geometry.pocketCenters(tableRect)
        val pocketPaint = Paint().apply {
            color = colorUniversal
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        for (c in pockets) {
            canvas.drawCircle(c.first, c.second, pocketRadius, pocketPaint)
        }

        // Pocket lines
        if (flags["lines"] == true) {
            for (c in pockets) {
                drawShadowLine(canvas, marker, c)
            }
            canvas.drawCircle(marker.first, marker.second, pocketRadius, mainPaint)
            for (c in pockets) {
                canvas.drawLine(marker.first, marker.second, c.first, c.second, mainPaint)
            }
        }

        // Single aim line
        if (flags["single"] == true) {
            drawShadowLine(canvas, p1, p2)
            canvas.drawLine(p1.first, p1.second, p2.first, p2.second, mainPaint)
        }

        // Bank / Double bank
        var segments = listOf<Pair<Point, Point>>()
        val dx = p2.first - p1.first
        val dy = p2.second - p1.second
        var snapped = false
        if ((flags["bank"] == true || flags["double_bank"] == true) && (dx != 0f || dy != 0f)) {
            val length = hypot(dx, dy)
            val vx = dx / length
            val vy = dy / length
            val maxBanks = if (flags["double_bank"] == true) 4 else 2
            val bankPaint = Paint().apply {
                color = colorUniversal
                strokeWidth = max(2.5f, thick + 1.5f)
                style = Paint.Style.STROKE
                isAntiAlias = true
                strokeCap = Paint.Cap.ROUND
            }

            drawShadowLine(canvas, p1, p2)
            canvas.drawLine(p1.first, p1.second, p2.first, p2.second, bankPaint)
            drawFlow(canvas, p1, p2)

            segments = Geometry.bankSegments(p2, Pair(vx, vy), tableRect, maxBanks)
            val lockR = pocketRadius * 1.4f
            val unlockR = lockR * 2.2f

            if (segments.isNotEmpty()) {
                val last = segments.last()
                val (nearest, dLast) = Geometry.nearestPocket(last.second, tableRect)
                if (snapActive && snapEndpoint != null) {
                    if (Geometry.dist(last.second, snapEndpoint!!) <= unlockR) {
                        segments = segments.toMutableList().apply {
                            set(size - 1, Pair(last.first, snapEndpoint!!))
                        }
                    } else {
                        snapActive = false
                        snapEndpoint = null
                    }
                }
                if (!snapActive && dLast <= lockR) {
                    snapActive = true
                    snapEndpoint = nearest
                    segments = segments.toMutableList().apply {
                        set(size - 1, Pair(last.first, snapEndpoint!!))
                    }
                }
                snapped = snapActive && snapEndpoint != null
                if (snapped && snapEndpoint != null) {
                    val pr = pocketRadius + 4f + 6f * pulse()
                    drawRing(canvas, snapEndpoint!!, pr, rgba((120 + 130 * pulse()).toInt()), 2.5f)
                    drawRing(canvas, snapEndpoint!!, pocketRadius + 2f, rgba(255), 1.5f)
                }
            }

            for ((i, seg) in segments.withIndex()) {
                drawShadowLine(canvas, seg.first, seg.second)
                canvas.drawLine(seg.first.first, seg.first.second, seg.second.first, seg.second.second, bankPaint)
                drawFlow(canvas, seg.first, seg.second, 60f + 10f * i)
                if (i < segments.size - 1) {
                    val dotPaint = Paint().apply {
                        color = rgba(200)
                        style = Paint.Style.FILL
                        isAntiAlias = true
                    }
                    canvas.drawCircle(seg.second.first, seg.second.second, 4.5f, dotPaint)
                }
            }
        }

        // Ghost ball + cut angle
        var info: Map<String, Any>? = null
        if (flags["ghost"] == true) {
            info = paintGhost(canvas, segments)
        }

        // Handles (Ball C and 8)
        canvas.drawCircle(p1.first, p1.second, handleRadius, borderPaint)
        canvas.drawCircle(p2.first, p2.second, handleRadius, borderPaint)
        if (carrying != null) {
            val c = if (carrying == "p1") p1 else p2
            drawRing(canvas, c, handleRadius + 6f + 4f * pulse(), rgba(210), 2.5f)
        }

        val textPaint = Paint().apply {
            color = Color.argb(240, 255, 255, 255)
            textSize = 28f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("C", p1.first, p1.second + 10f, textPaint)
        canvas.drawText("8", p2.first, p2.second + 10f, textPaint)

        // Grips (only shown in EDITING mode)
        if (currentMode == AppMode.EDITING) {
            val gripPaint = Paint().apply {
                color = Color.WHITE
                style = Paint.Style.FILL
                isAntiAlias = true
            }
            for (gp in getGripPoints()) {
                canvas.drawRect(gp.first - gripSize / 2f, gp.second - gripSize / 2f, gp.first + gripSize / 2f, gp.second + gripSize / 2f, gripPaint)
            }
        }

        if (flags["hud"] == true) {
            paintHud(canvas, info, segments, snapped)
        }
        paintToasts(canvas)
        paintMenuButton(canvas)
        if (showMenu) {
            paintSettingsMenu(canvas)
        }
    }

    private fun getGripPoints(): List<Point> {
        val r = tableRect
        val midX = (r.left + r.right) / 2f
        val midY = (r.top + r.bottom) / 2f
        return listOf(
            Pair(r.left, r.top),
            Pair(midX, r.top),
            Pair(r.right, r.top),
            Pair(r.left, midY),
            Pair(r.right, midY),
            Pair(r.left, r.bottom),
            Pair(midX, r.bottom),
            Pair(r.right, r.bottom)
        )
    }

    private fun drawShadowLine(canvas: Canvas, a: Point, b: Point) {
        val outerPaint = Paint().apply {
            color = rgba(30)
            strokeWidth = max(3f, pocketRadius * 0.8f)
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
        }
        val innerPaint = Paint().apply {
            color = rgba(70)
            strokeWidth = max(2f, pocketRadius * 0.5f)
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(a.first, a.second, b.first, b.second, outerPaint)
        canvas.drawLine(a.first, a.second, b.first, b.second, innerPaint)
    }

    private fun drawFlow(canvas: Canvas, a: Point, b: Point, speed: Float = 60f) {
        if (flags["animate"] != true) return
        val flowPaint = Paint().apply {
            color = rgba(230)
            strokeWidth = max(2f, lineThickness * 0.6f)
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(12f, 180f), (-t * speed))
        }
        canvas.drawLine(a.first, a.second, b.first, b.second, flowPaint)
    }

    private fun pulse(): Float = if (flags["animate"] == true) 0.5f + 0.5f * sin(t * 4f) else 0.5f

    private fun drawRing(canvas: Canvas, center: Point, radius: Float, color: Int, width: Float) {
        val p = Paint().apply {
            this.color = color
            this.strokeWidth = width
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        canvas.drawCircle(center.first, center.second, radius, p)
    }

    private fun paintGhost(canvas: Canvas, segments: List<Pair<Point, Point>>): Map<String, Any>? {
        if (Geometry.dist(p1, p2) < 1f) return null
        val best = Geometry.bestPocket(p1, p2, tableRect, ballRadius) ?: return null
        val (idx, angle) = best
        val pocket = Geometry.pocketCenters(tableRect)[idx]
        val ghost = Geometry.ghostBall(p2, pocket, ballRadius)

        val dashPaint = Paint().apply {
            color = rgba(220)
            strokeWidth = max(2f, lineThickness * 0.7f)
            style = Paint.Style.STROKE
            isAntiAlias = true
            pathEffect = DashPathEffect(floatArrayOf(15f, 15f), 0f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(p2.first, p2.second, pocket.first, pocket.second, dashPaint)

        val cueGhostPaint = Paint().apply {
            color = rgba(120)
            strokeWidth = 2f
            style = Paint.Style.STROKE
            isAntiAlias = true
            pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
        }
        canvas.drawLine(p1.first, p1.second, ghost.first, ghost.second, cueGhostPaint)

        val ghostBallPaint = Paint().apply {
            color = rgba(40)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawCircle(ghost.first, ghost.second, ballRadius, ghostBallPaint)
        drawRing(canvas, ghost, ballRadius, rgba(255), 2f)
        drawRing(canvas, pocket, pocketRadius + 4f + 3f * pulse(), rgba(190), 2.5f)

        return mapOf("pocket" to (idx + 1), "angle" to angle, "length" to (Geometry.dist(p1, p2) + Geometry.dist(p2, pocket)))
    }

    private fun paintHud(canvas: Canvas, info: Map<String, Any>?, segments: List<Pair<Point, Point>>, snapped: Boolean) {
        val modeStr = when (currentMode) {
            AppMode.HOME -> "🏠 Home (Paused)"
            AppMode.PLAYING -> "🔒 Playing (Aiming)"
            AppMode.EDITING -> "🔓 Editing (Table)"
        }
        val parts = mutableListOf(modeStr)
        if (info != null) {
            val angle = info["angle"] as Float
            val length = info["length"] as Float
            val pocket = info["pocket"] as Int
            val diff = Geometry.difficulty(angle, length, tableRect.width())
            parts.add("Cut ${angle.toInt()}° → P$pocket")
            parts.add(diff)
        }
        if (segments.isNotEmpty()) {
            parts.add("${max(0, segments.size - 1)} bank")
            if (snapped) parts.add("✔")
        }
        val text = parts.joinToString("   ·   ")
        drawPill(canvas, text, width / 2f, 35f, true)
    }

    private fun drawPill(canvas: Canvas, text: String, cx: Float, cy: Float, accent: Boolean) {
        val paint = Paint().apply {
            textSize = 24f
            isAntiAlias = true
            typeface = Typeface.DEFAULT_BOLD
        }
        val w = paint.measureText(text) + 40f
        val h = 42f
        val rect = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)

        val bgPaint = Paint().apply {
            color = Color.argb(230, 15, 17, 23)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawRoundRect(rect, h / 2f, h / 2f, bgPaint)

        if (accent) {
            val border = Paint().apply {
                color = rgba(160)
                strokeWidth = 1.5f
                style = Paint.Style.STROKE
                isAntiAlias = true
            }
            canvas.drawRoundRect(rect, h / 2f, h / 2f, border)
        }

        val textPaint = Paint().apply {
            color = Color.argb(245, 240, 242, 248)
            textSize = 22f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(text, cx, cy + 8f, textPaint)
    }

    private fun paintToasts(canvas: Canvas) {
        val now = System.currentTimeMillis()
        toasts.removeAll { now - it.second > 2000 }
        for ((i, toast) in toasts.reversed().withIndex()) {
            drawPill(canvas, toast.first, width / 2f, height - 60f - i * 50f, true)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        val pos = Point(x, y)

        if (event.action == MotionEvent.ACTION_DOWN) {
            // Tapping HUD at top center to cycle modes (Home -> Playing -> Editing -> Home)
            if (y in 0f..70f && x in (width / 2f - 250f)..(width / 2f + 250f)) {
                cycleMode()
                return true
            }
            // Tapping menu button (☰)
            if (Geometry.dist(pos, Point(70f, 60f)) <= 35f) {
                showMenu = !showMenu
                invalidate()
                return true
            }
            // Tapping inside settings menu when open
            if (showMenu) {
                val boxWidth = 360f
                val boxHeight = 600f
                val left = 30f
                val top = 110f
                if (x in left..(left + boxWidth) && y in top..(top + boxHeight)) {
                    if (y >= top + 45f && y <= top + 90f) {
                        val btnW = (boxWidth - 40f) / 3f
                        val btnX = x - (left + 20f)
                        if (btnX in 0f..btnW) {
                            currentMode = AppMode.HOME
                            toast("Mode: Home 🏠")
                        } else if (btnX in btnW..(btnW * 2f)) {
                            currentMode = AppMode.PLAYING
                            toast("Mode: Playing 🔒")
                        } else if (btnX in (btnW * 2f)..boxWidth) {
                            currentMode = AppMode.EDITING
                            toast("Mode: Editing 🔓")
                        }
                        invalidate()
                        return true
                    }

                    val relY = y - (top + 130f)
                    val idx = (relY / 45f).toInt()
                    val keys = listOf("lines", "single", "bank", "double_bank", "ghost", "hud", "animate", "snap")
                    if (idx in keys.indices && relY >= 0f) {
                        val k = keys[idx]
                        setFlag(k, flags[k] != true, notify = true)
                    } else if (y >= top + 510f && y <= top + 555f) {
                        if (x <= left + 165f) {
                            autoFitTable()
                        } else {
                            swapBalls()
                        }
                    }
                    invalidate()
                    return true
                } else {
                    showMenu = false
                    invalidate()
                    return true
                }
            }
        }

        if (currentMode == AppMode.HOME) return false

        if (currentMode == AppMode.PLAYING) {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    for (name in listOf("p1", "p2")) {
                        val pt = if (name == "p1") p1 else p2
                        if (Geometry.dist(pos, pt) <= handleRadius * 1.8f) {
                            carrying = name
                            lastTarget = name
                            invalidate()
                            return true
                        }
                    }
                    if (Geometry.dist(pos, marker) <= pocketRadius * 1.8f) {
                        draggingHandle = "marker"
                        return true
                    }
                    return false // Pass all other touches through to game!
                }
                MotionEvent.ACTION_MOVE -> {
                    if (carrying != null) {
                        placeBall(carrying!!, pos)
                        invalidate()
                        return true
                    }
                    if (draggingHandle == "marker") {
                        marker = Geometry.clampToRect(pos, tableRect)
                        invalidate()
                        return true
                    }
                    return false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (carrying != null || draggingHandle != null) {
                        carrying = null
                        draggingHandle = null
                        return true
                    }
                    return false
                }
            }
            return false
        }

        // EDITING mode: capture all touches for table editing and balls
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                for (name in listOf("p1", "p2")) {
                    val pt = if (name == "p1") p1 else p2
                    if (Geometry.dist(pos, pt) <= handleRadius * 1.8f) {
                        carrying = name
                        lastTarget = name
                        invalidate()
                        return true
                    }
                }
                if (Geometry.dist(pos, marker) <= pocketRadius * 1.8f) {
                    draggingHandle = "marker"
                    return true
                }
                val grips = getGripPoints()
                for ((i, gp) in grips.withIndex()) {
                    if (Geometry.dist(pos, gp) <= gripSize * 1.5f) {
                        draggingHandle = Pair("grip", i)
                        return true
                    }
                }
                if (tableRect.left <= x && x <= tableRect.right && tableRect.top <= y && y <= tableRect.bottom) {
                    draggingHandle = "table"
                    carryOffset = Point(x - tableRect.left, y - tableRect.top)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (carrying != null) {
                    placeBall(carrying!!, pos)
                    invalidate()
                    return true
                }
                if (draggingHandle == "marker") {
                    marker = Geometry.clampToRect(pos, tableRect)
                    invalidate()
                    return true
                }
                if (draggingHandle is Pair<*, *>) {
                    val pair = draggingHandle as Pair<*, *>
                    if (pair.first == "grip") {
                        val idx = pair.second as Int
                        var l = tableRect.left
                        var t = tableRect.top
                        var r = tableRect.right
                        var b = tableRect.bottom
                        when (idx) {
                            0 -> { l = min(pos.first, r - 120f); t = min(pos.second, b - 80f) }
                            1 -> { t = min(pos.second, b - 80f) }
                            2 -> { r = max(pos.first, l + 120f); t = min(pos.second, b - 80f) }
                            3 -> { l = min(pos.first, r - 120f) }
                            4 -> { r = max(pos.first, l + 120f) }
                            5 -> { l = min(pos.first, r - 120f); b = max(pos.second, t + 80f) }
                            6 -> { b = max(pos.second, t + 80f) }
                            7 -> { r = max(pos.first, l + 120f); b = max(pos.second, t + 80f) }
                        }
                        tableRect = Quad(l, t, r, b)
                        keepPointsInside()
                        invalidate()
                        return true
                    }
                }
                if (draggingHandle == "table") {
                    val w = tableRect.width()
                    val h = tableRect.height()
                    val newLeft = x - carryOffset.first
                    val newTop = y - carryOffset.second
                    val dpX = newLeft - tableRect.left
                    val dpY = newTop - tableRect.top
                    tableRect = Quad(newLeft, newTop, newLeft + w, newTop + h)
                    p1 = Point(p1.first + dpX, p1.second + dpY)
                    p2 = Point(p2.first + dpX, p2.second + dpY)
                    marker = Point(marker.first + dpX, marker.second + dpY)
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                draggingHandle = null
            }
        }
        return true
    }

    private fun keepPointsInside() {
        p1 = Geometry.clampToRect(p1, tableRect)
        p2 = Geometry.clampToRect(p2, tableRect)
        marker = Geometry.clampToRect(marker, tableRect)
    }

    private fun placeBall(which: String, pt: Point) {
        val clamped = Geometry.clampToRect(pt, tableRect)
        val (nearest, d) = Geometry.nearestPocket(clamped, tableRect)
        val finalPt = if (d <= snapThresh) nearest else clamped
        if (which == "p1") p1 = finalPt else p2 = finalPt
    }

    fun swapBalls() {
        val temp = p1
        p1 = p2
        p2 = temp
        lastTarget = if (lastTarget == "p1") "p2" else "p1"
        toast("Swapped cue and object ball")
        invalidate()
    }

    fun toggleHelp() {
        showHelp = !showHelp
        invalidate()
    }

    private fun paintMenuButton(canvas: Canvas) {
        val bg = Paint().apply {
            color = Color.argb(235, 24, 26, 33)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val border = Paint().apply {
            color = Color.argb(120, 255, 255, 255)
            strokeWidth = 2f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        canvas.drawCircle(70f, 60f, 28f, bg)
        canvas.drawCircle(70f, 60f, 28f, border)

        val tp = Paint().apply {
            color = Color.WHITE
            textSize = 28f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("☰", 70f, 69f, tp)
    }

    private fun paintSettingsMenu(canvas: Canvas) {
        val boxWidth = 360f
        val boxHeight = 600f
        val left = 30f
        val top = 110f
        val rect = RectF(left, top, left + boxWidth, top + boxHeight)

        val bg = Paint().apply {
            color = Color.argb(245, 20, 22, 30)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val border = Paint().apply {
            color = Color.argb(80, 255, 255, 255)
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        canvas.drawRoundRect(rect, 20f, 20f, bg)
        canvas.drawRoundRect(rect, 20f, 20f, border)

        val tp = Paint().apply {
            color = Color.WHITE
            textSize = 24f
            isAntiAlias = true
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("⚙️ Pool Aim Settings", left + 20f, top + 35f, tp)

        // Mode switch buttons at top of menu
        val modeY = top + 45f
        val btnW = (boxWidth - 40f) / 3f
        val homeCol = if (currentMode == AppMode.HOME) Color.parseColor("#4CD964") else Color.argb(40, 255, 255, 255)
        val playCol = if (currentMode == AppMode.PLAYING) Color.parseColor("#4CD964") else Color.argb(40, 255, 255, 255)
        val editCol = if (currentMode == AppMode.EDITING) Color.parseColor("#4CD964") else Color.argb(40, 255, 255, 255)

        val modeBtnPaint = Paint().apply { style = Paint.Style.FILL; isAntiAlias = true }

        modeBtnPaint.color = homeCol
        canvas.drawRoundRect(RectF(left + 20f, modeY, left + 20f + btnW - 5f, modeY + 38f), 8f, 8f, modeBtnPaint)
        modeBtnPaint.color = playCol
        canvas.drawRoundRect(RectF(left + 25f + btnW, modeY, left + 25f + btnW * 2f - 5f, modeY + 38f), 8f, 8f, modeBtnPaint)
        modeBtnPaint.color = editCol
        canvas.drawRoundRect(RectF(left + 30f + btnW * 2f, modeY, left + left + boxWidth - 20f, modeY + 38f), 8f, 8f, modeBtnPaint)

        val modeText = Paint().apply { color = Color.WHITE; textSize = 15f; isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
        canvas.drawText("🏠 Home", left + 20f + (btnW - 5f) / 2f, modeY + 24f, modeText)
        canvas.drawText("🔒 Play", left + 25f + btnW + (btnW - 5f) / 2f, modeY + 24f, modeText)
        canvas.drawText("🔓 Edit", left + 30f + btnW * 2f + (btnW - 5f) / 2f, modeY + 24f, modeText)

        val items = listOf(
            Pair("Pocket lines", "lines"),
            Pair("Single aim line", "single"),
            Pair("Bank shot", "bank"),
            Pair("Double bank", "double_bank"),
            Pair("Ghost ball", "ghost"),
            Pair("Shot HUD", "hud"),
            Pair("Animations", "animate"),
            Pair("Snap to pockets", "snap")
        )

        val itemPaint = Paint().apply {
            color = Color.argb(230, 232, 234, 240)
            textSize = 21f
            isAntiAlias = true
        }

        for ((i, item) in items.withIndex()) {
            val y = top + 130f + i * 45f
            canvas.drawText(item.first, left + 20f, y, itemPaint)
            val active = flags[item.second] == true
            val statusPaint = Paint().apply {
                color = if (active) Color.parseColor("#4CD964") else Color.parseColor("#8A90A2")
                textSize = 21f
                isAntiAlias = true
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(if (active) "ON" else "OFF", left + boxWidth - 20f, y, statusPaint)
        }

        // Action buttons at bottom
        val btnY = top + 510f
        val btnPaint = Paint().apply {
            color = Color.argb(60, 255, 255, 255)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawRoundRect(RectF(left + 20f, btnY, left + 165f, btnY + 44f), 12f, 12f, btnPaint)
        canvas.drawRoundRect(RectF(left + 175f, btnY, left + boxWidth - 20f, btnY + 44f), 12f, 12f, btnPaint)

        val btnText = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("📐 Auto-Fit", left + 92.5f, btnY + 28f, btnText)
        canvas.drawText("🔄 Swap C/8", left + 267.5f, btnY + 28f, btnText)
    }
}

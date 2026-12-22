package com.antigem.poolaim

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class PoolOverlayView(context: Context, private val onMinimize: () -> Unit, private val onLockChanged: (Boolean) -> Unit = {}) : View(context) {

    companion object {
        val DEFAULT_TABLE = Quad(34f, 171f, 1133f, 569f)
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

    var locked = false
    var showHelp = false
    var showMenu = false
    var lineThickness = 3f
    var windowOpacity = 0.95f
    var colorUniversal = Color.WHITE

    private var tableRect = DEFAULT_TABLE
    private var p1 = Point(300f, 350f)
    private var p2 = Point(800f, 350f)
    private var marker = Point(583f, 370f)
    private var lastTarget = "p2"

    private var carrying: String? = null
    private var carryOffset = Point(0f, 0f)
    private var draggingHandle: Any? = null
    private var snapActive = false
    private var snapEndpoint: Point? = null

    private val cornerRadius = 22f
    private val pocketRadius = 22f
    private val handleRadius = 22f
    private val gripSize = 32f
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
        resetLayout()
        startAnimationLoop()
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

    fun resetLayout() {
        tableRect = Quad(100f, 200f, 1000f, 600f)
        p1 = Point(300f, 400f)
        p2 = Point(800f, 400f)
        marker = Point(550f, 400f)
        lastTarget = "p2"
        snapActive = false
        snapEndpoint = null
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
            toast("$name: ${if (value) "ON" else "OFF"}")
        }
        invalidate()
    }

    fun getFlags(): Map<String, Boolean> = flags

    private fun rgba(alpha: Int): Int {
        val r = Color.red(colorUniversal)
        val g = Color.green(colorUniversal)
        val b = Color.blue(colorUniversal)
        return Color.argb(alpha, r, g, b)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val thick = lineThickness

        val borderPaint = Paint().apply {
            color = Color.WHITE
            strokeWidth = 3f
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
            strokeWidth = 1f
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
                strokeWidth = max(2f, thick + 1f)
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
                    val pr = pocketRadius + 3f + 5f * pulse()
                    drawRing(canvas, snapEndpoint!!, pr, rgba((120 + 130 * pulse()).toInt()), 2f)
                    drawRing(canvas, snapEndpoint!!, pocketRadius + 2f, rgba(255), 1f)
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
                    canvas.drawCircle(seg.second.first, seg.second.second, 3.5f, dotPaint)
                }
            }
        }

        // Ghost ball + cut angle
        var info: Map<String, Any>? = null
        if (flags["ghost"] == true) {
            info = paintGhost(canvas, segments)
        }

        // Handles (Ball C and 8)
        canvas.drawCircle(p1.first, p1.second, pocketRadius, borderPaint)
        canvas.drawCircle(p2.first, p2.second, pocketRadius, borderPaint)
        if (carrying != null) {
            val c = if (carrying == "p1") p1 else p2
            drawRing(canvas, c, pocketRadius + 4f + 4f * pulse(), rgba(210), 2f)
        }

        val textPaint = Paint().apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 24f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("C", p1.first, p1.second + 8f, textPaint)
        canvas.drawText("8", p2.first, p2.second + 8f, textPaint)

        // Grips
        if (!locked) {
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
        if (showHelp) {
            paintHelp(canvas)
        }
        paintMenuButton(canvas)
        if (showMenu) {
            paintSettingsMenu(canvas)
        }
        if (!locked) {
            paintBottomToolbar(canvas)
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
            strokeWidth = max(2f, pocketRadius)
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
        }
        val innerPaint = Paint().apply {
            color = rgba(70)
            strokeWidth = max(2f, pocketRadius * 0.6f)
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
            strokeWidth = max(1.5f, lineThickness * 0.6f)
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(10f, 160f), (-t * speed))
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
            strokeWidth = max(1.5f, lineThickness * 0.7f)
            style = Paint.Style.STROKE
            isAntiAlias = true
            pathEffect = DashPathEffect(floatArrayOf(15f, 15f), 0f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(p2.first, p2.second, pocket.first, pocket.second, dashPaint)

        val cueGhostPaint = Paint().apply {
            color = rgba(120)
            strokeWidth = 1.5f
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
        drawRing(canvas, ghost, ballRadius, rgba(255), 1.8f)
        drawRing(canvas, pocket, pocketRadius + 4f + 3f * pulse(), rgba(190), 2f)

        return mapOf("pocket" to (idx + 1), "angle" to angle, "length" to (Geometry.dist(p1, p2) + Geometry.dist(p2, pocket)))
    }

    private fun paintHud(canvas: Canvas, info: Map<String, Any>?, segments: List<Pair<Point, Point>>, snapped: Boolean) {
        val parts = mutableListOf(if (locked) "🔒 Locked" else "🔓 Unlocked")
        if (info != null) {
            val angle = info["angle"] as Float
            val length = info["length"] as Float
            val pocket = info["pocket"] as Int
            val diff = Geometry.difficulty(angle, length, tableRect.width())
            parts.add("Cut ${angle.toInt()}° → pocket $pocket")
            parts.add(diff)
        }
        if (segments.isNotEmpty()) {
            parts.add("${max(0, segments.size - 1)} bank${if (segments.size != 2) "s" else ""}")
            if (snapped) parts.add("pocketed ✔")
        }
        val text = parts.joinToString("   ·   ")
        drawPill(canvas, text, width / 2f, 35f, true)
    }

    private fun drawPill(canvas: Canvas, text: String, cx: Float, cy: Float, accent: Boolean) {
        val paint = Paint().apply {
            textSize = 28f
            isAntiAlias = true
            typeface = Typeface.DEFAULT_BOLD
        }
        val w = paint.measureText(text) + 50f
        val h = 44f
        val rect = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)

        val bgPaint = Paint().apply {
            color = Color.argb(215, 15, 17, 23)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawRoundRect(rect, h / 2f, h / 2f, bgPaint)

        if (accent) {
            val border = Paint().apply {
                color = rgba(160)
                strokeWidth = 1f
                style = Paint.Style.STROKE
                isAntiAlias = true
            }
            canvas.drawRoundRect(rect, h / 2f, h / 2f, border)
        }

        val textPaint = Paint().apply {
            color = Color.argb(240, 240, 242, 248)
            textSize = 28f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(text, cx, cy + 10f, textPaint)
    }

    private fun paintToasts(canvas: Canvas) {
        val now = System.currentTimeMillis()
        toasts.removeAll { now - it.second > 2000 }
        for ((i, toast) in toasts.reversed().withIndex()) {
            drawPill(canvas, toast.first, width / 2f, height - 100f - i * 60f, true)
        }
    }

    private fun paintHelp(canvas: Canvas) {
        val boxWidth = min(width - 80f, 600f)
        val boxHeight = 700f
        val left = (width - boxWidth) / 2f
        val top = (height - boxHeight) / 2f
        val rect = RectF(left, top, left + boxWidth, top + boxHeight)

        val bgPaint = Paint().apply {
            color = Color.argb(240, 18, 20, 27)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawRoundRect(rect, 24f, 24f, bgPaint)

        val textPaint = Paint().apply {
            color = Color.WHITE
            textSize = 32f
            isAntiAlias = true
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("Pool Aim — Guide", left + 40f, top + 60f, textPaint)

        val descPaint = Paint().apply {
            color = Color.argb(215, 215, 218, 228)
            textSize = 24f
            isAntiAlias = true
        }
        val guides = listOf(
            "• Drag table inside to move it.",
            "• Drag corner/edge grips to resize table.",
            "• Drag 'C' (cue ball) and '8' (object ball) to place them.",
            "• Pockets snap automatically when close.",
            "• Use settings or buttons to toggle features."
        )
        for ((i, g) in guides.withIndex()) {
            canvas.drawText(g, left + 40f, top + 120f + i * 50f, descPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        val pos = Point(x, y)

        if (event.action == MotionEvent.ACTION_DOWN) {
            // Tapping HUD at top center to toggle lock
            if (y in 0f..70f && x in (width / 2f - 250f)..(width / 2f + 250f)) {
                toggleLock()
                return true
            }
            // Tapping menu button (☰)
            if (Geometry.dist(pos, Point(70f, 130f)) <= 35f) {
                showMenu = !showMenu
                invalidate()
                return true
            }
            // Tapping bottom toolbar when unlocked
            if (!locked && y >= height - 90f) {
                val tbWidth = min(width - 40f, 600f)
                val tbLeft = (width - tbWidth) / 2f
                if (x in tbLeft..(tbLeft + tbWidth)) {
                    val btnW = tbWidth / 4f
                    val btnIdx = ((x - tbLeft) / btnW).toInt()
                    when (btnIdx) {
                        0 -> toggleLock()
                        1 -> autoFitTable()
                        2 -> swapBalls()
                        3 -> { showMenu = !showMenu; invalidate() }
                    }
                    return true
                }
            }
            // Tapping inside settings menu when open
            if (showMenu) {
                val boxWidth = 340f
                val boxHeight = 540f
                val left = 40f
                val top = 175f
                if (x in left..(left + boxWidth) && y in top..(top + boxHeight)) {
                    val relY = y - (top + 90f)
                    val idx = (relY / 45f).toInt()
                    val keys = listOf("lines", "single", "bank", "double_bank", "ghost", "hud", "animate", "snap")
                    if (idx in keys.indices && relY >= 0f) {
                        val k = keys[idx]
                        setFlag(k, flags[k] != true, notify = true)
                    } else if (y >= top + 460f && y <= top + 500f) {
                        if (x <= left + 145f) {
                            swapBalls()
                        } else if (x >= left + 155f) {
                            resetLayout()
                        }
                    }
                    return true
                } else {
                    showMenu = false
                    invalidate()
                    return true
                }
            }
        }

        if (locked) return false // Pass touch through to game when locked

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (carrying != null) {
                    placeBall(carrying!!, pos)
                    carrying = null
                    invalidate()
                    return true
                }
                for (name in listOf("p1", "p2")) {
                    val pt = if (name == "p1") p1 else p2
                    if (Geometry.dist(pos, pt) <= handleRadius * 1.5f) {
                        carrying = name
                        lastTarget = name
                        invalidate()
                        return true
                    }
                }
                if (Geometry.dist(pos, marker) <= pocketRadius * 1.5f) {
                    draggingHandle = "marker"
                    return true
                }
                if (!locked) {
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

    fun toggleLock() {
        locked = !locked
        toast(if (locked) "Locked 🔒 (Click-through enabled)" else "Unlocked 🔓 (Editing mode)")
        onLockChanged(locked)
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
        canvas.drawCircle(70f, 130f, 30f, bg)
        canvas.drawCircle(70f, 130f, 30f, border)

        val tp = Paint().apply {
            color = Color.WHITE
            textSize = 32f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("☰", 70f, 141f, tp)
    }

    private fun paintSettingsMenu(canvas: Canvas) {
        val boxWidth = 340f
        val boxHeight = 540f
        val left = 40f
        val top = 175f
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
            textSize = 28f
            isAntiAlias = true
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("⚙️ Pool Aim Settings", left + 20f, top + 45f, tp)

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
            textSize = 22f
            isAntiAlias = true
        }

        for ((i, item) in items.withIndex()) {
            val y = top + 90f + i * 45f
            canvas.drawText(item.first, left + 20f, y, itemPaint)
            val active = flags[item.second] == true
            val statusPaint = Paint().apply {
                color = if (active) Color.parseColor("#4CD964") else Color.parseColor("#8A90A2")
                textSize = 22f
                isAntiAlias = true
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(if (active) "ON" else "OFF", left + boxWidth - 20f, y, statusPaint)
        }

        // Action buttons at bottom
        val btnY = top + 460f
        val btnPaint = Paint().apply {
            color = Color.argb(40, 255, 255, 255)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawRoundRect(RectF(left + 20f, btnY, left + 145f, btnY + 40f), 10f, 10f, btnPaint)
        canvas.drawRoundRect(RectF(left + 155f, btnY, left + boxWidth - 20f, btnY + 40f), 10f, 10f, btnPaint)

        val btnText = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("Swap Balls", left + 82.5f, btnY + 26f, btnText)
        canvas.drawText("Reset Table", left + 247.5f, btnY + 26f, btnText)
    }

    fun autoFitTable() {
        val sw = width.toFloat()
        val sh = height.toFloat()
        if (sw <= 0f || sh <= 0f) return
        val tw = sw * 0.85f
        val th = tw * 0.55f
        val left = (sw - tw) / 2f
        val top = (sh - th) / 2f - 40f
        tableRect = Quad(left, top, left + tw, top + th)
        p1 = Point(left + tw * 0.25f, top + th * 0.5f)
        p2 = Point(left + tw * 0.75f, top + th * 0.5f)
        marker = Point(left + tw * 0.5f, top + th * 0.5f)
        toast("Table auto-fitted to screen ✔")
        invalidate()
    }

    private fun paintBottomToolbar(canvas: Canvas) {
        val tbWidth = min(width - 40f, 600f)
        val tbLeft = (width - tbWidth) / 2f
        val tbTop = height - 85f
        val tbBottom = height - 25f
        val rect = RectF(tbLeft, tbTop, tbLeft + tbWidth, tbBottom)

        val bg = Paint().apply {
            color = Color.argb(235, 20, 22, 30)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val border = Paint().apply {
            color = Color.argb(80, 255, 255, 255)
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        canvas.drawRoundRect(rect, 16f, 16f, bg)
        canvas.drawRoundRect(rect, 16f, 16f, border)

        val btnW = tbWidth / 4f
        val labels = listOf("🔒 Lock", "📐 Auto-Fit", "🔄 Swap", "⚙️ Menu")
        val tp = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val divider = Paint().apply {
            color = Color.argb(40, 255, 255, 255)
            strokeWidth = 1f
        }

        for (i in 0 until 4) {
            val cx = tbLeft + btnW * i + btnW / 2f
            canvas.drawText(labels[i], cx, tbTop + 37f, tp)
            if (i > 0) {
                val dx = tbLeft + btnW * i
                canvas.drawLine(dx, tbTop + 10f, dx, tbBottom - 10f, divider)
            }
        }
    }
}

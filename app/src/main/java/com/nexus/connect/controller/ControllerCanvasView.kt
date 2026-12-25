package com.nexus.connect.controller

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.nexus.connect.rgb.RgbEngine
import com.nexus.connect.rgb.RgbSettings
import com.nexus.connect.shared_protocol.PadButton
import com.nexus.connect.themes.ControllerTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Custom multi-touch controller surface.
 *
 * Raw MotionEvents are processed here (not in Compose) and forwarded to the
 * ControllerInputEngine, which owns per-pointer button/d-pad/stick state.
 * Drawing is a pure function of the engine state + theme + RGB tick.
 */
class ControllerCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    private enum class PointerKind { BUTTON, DPAD, LEFT_STICK, RIGHT_STICK }

    private data class FaceGeom(val slot: ButtonSlot, val x: Float, val y: Float)
    private data class ShoulderGeom(val slot: ButtonSlot, val rect: RectF)
    private data class CenterGeom(val slot: ButtonSlot, val rect: RectF)

    private data class Geometry(
        val w: Float, val h: Float, val u: Float,
        val btnRadius: Float, val faceSpread: Float, val faceCx: Float, val faceCy: Float,
        val dpadCx: Float, val dpadCy: Float, val dpadHalf: Float,
        val leftX: Float, val leftY: Float, val rightX: Float, val rightY: Float, val stickRadius: Float,
        val centerX: Float, val centerY: Float,
        val face: List<FaceGeom>, val shoulders: List<ShoulderGeom>, val centers: List<CenterGeom>,
        val anchors: Map<String, Pair<Float, Float>>
    )

    private var engine: ControllerInputEngine? = null
    /** When true, leave the background clear so Compose artwork can show behind controls. */
    var transparent: Boolean = false
        private set
    private var theme: ControllerTheme = com.nexus.connect.themes.BuiltInThemes.xbox
    private var rgb: RgbSettings = RgbSettings()
    private var config: ControllerConfig = ControllerConfig()
    private var rgbTimeMs: Long = 0L
    var editMode: Boolean = false
        private set
    private var hapticsEnabled: Boolean = true

    private val pointerKinds = HashMap<Int, PointerKind>()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val path = Path()
    private var previewOffsets: MutableMap<String, ControlOffset>? = null
    private var dragCluster: String? = null
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragBaseOffset = ControlOffset()

    var onOffsetsEdited: ((Map<String, ControlOffset>) -> Unit)? = null

    fun attachEngine(inputEngine: ControllerInputEngine) {
        if (engine === inputEngine) return
        engine = inputEngine
        inputEngine.onDigitalPress = {
            if (hapticsEnabled) {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
        invalidate()
    }

    /** Clear the background while keeping the controller controls visible. */
    fun setTransparent(transparent: Boolean) {
        if (this.transparent != transparent) {
            this.transparent = transparent
            invalidate()
        }
    }

    /** Called from Compose's AndroidView update block. Invalidates only on change. */
    fun updateState(
        newTheme: ControllerTheme,
        newRgb: RgbSettings,
        newConfig: ControllerConfig,
        newRgbTimeMs: Long,
        newEditMode: Boolean,
        newHaptics: Boolean
    ) {
        var changed = false
        if (newConfig != config) {
            config = newConfig
            previewOffsets = null
            changed = true
        }
        if (newEditMode != editMode) {
            editMode = newEditMode
            dragCluster = null
            previewOffsets = null
            if (editMode) {
                pointerKinds.clear()
                engine?.reset()
            }
            changed = true
        }
        if (newTheme != theme) {
            theme = newTheme; changed = true
        }
        if (newRgb != rgb) {
            rgb = newRgb; changed = true
        }
        if (newRgbTimeMs != rgbTimeMs) {
            rgbTimeMs = newRgbTimeMs; changed = true
        }
        if (newHaptics != hapticsEnabled) {
            hapticsEnabled = newHaptics
        }
        if (changed) invalidate()
    }

    override fun onDetachedFromWindow() {
        pointerKinds.clear()
        engine?.reset()
        super.onDetachedFromWindow()
    }

    // ------------------------------------------------------------------
    // Geometry
    // ------------------------------------------------------------------
    private fun currentOffset(cluster: String): ControlOffset =
        previewOffsets?.get(cluster) ?: config.offset(cluster)

    private fun computeGeometry(w: Float, h: Float): Geometry {
        val u = min(w, h * 1.42f) / 100f
        val scale = theme.buttonSizeScale.coerceIn(0.75f, 1.3f)
        val btnR = 7.3f * u * scale
        val spread = 9.2f * u
        val stickScale = scale.coerceIn(0.86f, 1.15f)
        val stickR = 9.5f * u * stickScale
        val dpadHalf = 15.2f * u
        val shoulderW = 17f * u
        val shoulderH = 5.6f * u
        val shoulderGap = 1.6f * u
        val shoulderCluster = shoulderW * 2 + shoulderGap

        fun clamp(v: Float, lo: Float, hi: Float): Float = if (lo > hi) (lo + hi) / 2f else v.coerceIn(lo, hi)

        // D-pad (left side)
        val offD = currentOffset(ControllerConfig.CLUSTER_DPAD)
        val dpadCx = clamp(2.5f * u + dpadHalf + offD.dx * w, dpadHalf + 1.5f * u, w - dpadHalf - 1.5f * u)
        val dpadCy = clamp(0.63f * h + offD.dy * h, dpadHalf + 12f * u, h - dpadHalf - 1.5f * u)

        // Face buttons (right side)
        val offF = currentOffset(ControllerConfig.CLUSTER_FACE)
        val faceCx = clamp(w - (2.5f * u + spread + btnR) + offF.dx * w, spread + btnR + 1.5f * u, w - spread - btnR - 1.5f * u)
        val faceCy = clamp(0.63f * h + offF.dy * h, spread + btnR + 12f * u, h - spread - btnR - 1.5f * u)
        val face = listOf(
            FaceGeom(ButtonSlot.NORTH, faceCx, faceCy - spread),
            FaceGeom(ButtonSlot.EAST, faceCx + spread, faceCy),
            FaceGeom(ButtonSlot.SOUTH, faceCx, faceCy + spread),
            FaceGeom(ButtonSlot.WEST, faceCx - spread, faceCy)
        )

        // Sticks
        val offLS = currentOffset(ControllerConfig.CLUSTER_LEFT_STICK)
        val leftX = clamp(0.27f * w + offLS.dx * w, stickR + 1.5f * u, w - stickR - 1.5f * u)
        val leftY = clamp(0.80f * h + offLS.dy * h, stickR + 10f * u, h - stickR - 1.5f * u)
        val offRS = currentOffset(ControllerConfig.CLUSTER_RIGHT_STICK)
        val rightX = clamp(0.73f * w + offRS.dx * w, stickR + 1.5f * u, w - stickR - 1.5f * u)
        val rightY = clamp(0.80f * h + offRS.dy * h, stickR + 10f * u, h - stickR - 1.5f * u)

        // Center cluster
        val offC = currentOffset(ControllerConfig.CLUSTER_CENTER)
        val halfCapsuleW = 5.2f * u
        val halfCapsuleH = 2.6f * u
        val centerY = clamp(0.90f * h + offC.dy * h, halfCapsuleH + 1.5f * u, h - halfCapsuleH - 1.5f * u)
        val gapCenter = 14.2f * u
        val baseCenterX = 0.5f * w + offC.dx * w
        val minCx = gapCenter + halfCapsuleW + 1.5f * u
        val cx = clamp(baseCenterX, minCx, w - minCx)
        val centers = listOf(
            CenterGeom(ButtonSlot.SELECT, RectF(cx - gapCenter - halfCapsuleW, centerY - halfCapsuleH, cx - gapCenter + halfCapsuleW, centerY + halfCapsuleH)),
            CenterGeom(ButtonSlot.HOME, RectF(cx - halfCapsuleW, centerY - halfCapsuleH, cx + halfCapsuleW, centerY + halfCapsuleH)),
            CenterGeom(ButtonSlot.START, RectF(cx + gapCenter - halfCapsuleW, centerY - halfCapsuleH, cx + gapCenter + halfCapsuleW, centerY + halfCapsuleH))
        )

        // Shoulders (mirrored pair)
        val offS = currentOffset(ControllerConfig.CLUSTER_SHOULDERS)
        val leftShoulderX = clamp(2.2f * u + offS.dx * w, 1f * u, w - shoulderCluster - 1f * u)
        val shoulderTop = maxOf(8.5f * u, 56f * resources.displayMetrics.density)
        val shoulderY = clamp(shoulderTop + offS.dy * h, shoulderTop, h * 0.30f)
        val rightShoulderX = w - leftShoulderX - shoulderCluster
        val shoulders = listOf(
            ShoulderGeom(ButtonSlot.L2, RectF(leftShoulderX, shoulderY, leftShoulderX + shoulderW, shoulderY + shoulderH)),
            ShoulderGeom(ButtonSlot.L1, RectF(leftShoulderX + shoulderW + shoulderGap, shoulderY, leftShoulderX + shoulderCluster, shoulderY + shoulderH)),
            ShoulderGeom(ButtonSlot.R1, RectF(rightShoulderX, shoulderY, rightShoulderX + shoulderW, shoulderY + shoulderH)),
            ShoulderGeom(ButtonSlot.R2, RectF(rightShoulderX + shoulderW + shoulderGap, shoulderY, rightShoulderX + shoulderCluster, shoulderY + shoulderH))
        )

        val anchors = mapOf(
            ControllerConfig.CLUSTER_DPAD to (dpadCx to dpadCy),
            ControllerConfig.CLUSTER_FACE to (faceCx to faceCy),
            ControllerConfig.CLUSTER_LEFT_STICK to (leftX to leftY),
            ControllerConfig.CLUSTER_RIGHT_STICK to (rightX to rightY),
            ControllerConfig.CLUSTER_CENTER to (cx to centerY),
            ControllerConfig.CLUSTER_SHOULDERS to (leftShoulderX + shoulderCluster / 2f to shoulderY + shoulderH / 2f)
        )

        return Geometry(
            w, h, u, btnR, spread, faceCx, faceCy, dpadCx, dpadCy, dpadHalf,
            leftX, leftY, rightX, rightY, stickR, cx, centerY, face, shoulders, centers, anchors
        )
    }

    // ------------------------------------------------------------------
    // Touch handling
    // ------------------------------------------------------------------
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (width == 0 || height == 0) return false
        if (editMode) return handleEditTouch(event)
        val eng = engine ?: return false
        val w = width.toFloat()
        val h = height.toFloat()
        val geom = computeGeometry(w, h)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                handlePointerDown(eng, geom, pointerId, event.getX(index), event.getY(index))
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    val kind = pointerKinds[id] ?: continue
                    val x = event.getX(i)
                    val y = event.getY(i)
                    when (kind) {
                        PointerKind.DPAD -> {
                            val dx = (x - geom.dpadCx) / geom.dpadHalf
                            val dy = (y - geom.dpadCy) / geom.dpadHalf
                            eng.onDpad(id, true, dx, dy)
                        }
                        PointerKind.LEFT_STICK -> {
                            eng.onStick(id, true, (x - geom.leftX) / geom.stickRadius, (y - geom.leftY) / geom.stickRadius, true)
                        }
                        PointerKind.RIGHT_STICK -> {
                            eng.onStick(id, false, (x - geom.rightX) / geom.stickRadius, (y - geom.rightY) / geom.stickRadius, true)
                        }
                        PointerKind.BUTTON -> Unit
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                pointerKinds.remove(id)
                eng.releasePointer(id)
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pointerKinds.clear()
                eng.reset()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handlePointerDown(eng: ControllerInputEngine, geom: Geometry, pointerId: Int, x: Float, y: Float) {
        // 1. Shoulder buttons
        for (s in geom.shoulders) {
            if (s.rect.contains(x, y)) {
                eng.onButtonDown(pointerId, s.slot)
                pointerKinds[pointerId] = PointerKind.BUTTON
                return
            }
        }
        // 2. Face buttons
        for (f in geom.face) {
            if (hypot((x - f.x).toDouble(), (y - f.y).toDouble()) <= geom.btnRadius * 1.16) {
                eng.onButtonDown(pointerId, f.slot)
                pointerKinds[pointerId] = PointerKind.BUTTON
                return
            }
        }
        // 3. Center capsules
        for (c in geom.centers) {
            if (c.rect.contains(x, y)) {
                eng.onButtonDown(pointerId, c.slot)
                pointerKinds[pointerId] = PointerKind.BUTTON
                return
            }
        }
        // 4. D-pad (first pointer wins ownership)
        val dpadX = abs(x - geom.dpadCx) / geom.dpadHalf
        val dpadY = abs(y - geom.dpadCy) / geom.dpadHalf
        val insideDpadArms = (dpadX <= 1.02f && dpadY <= 0.56f) ||
            (dpadX <= 0.56f && dpadY <= 1.02f)
        if (insideDpadArms && pointerKinds.values.none { it == PointerKind.DPAD }) {
            pointerKinds[pointerId] = PointerKind.DPAD
            eng.onDpad(pointerId, true, (x - geom.dpadCx) / geom.dpadHalf, (y - geom.dpadCy) / geom.dpadHalf)
            return
        }
        // 5. Analog sticks
        val leftDist = hypot((x - geom.leftX).toDouble(), (y - geom.leftY).toDouble()).toFloat()
        val rightDist = hypot((x - geom.rightX).toDouble(), (y - geom.rightY).toDouble()).toFloat()
        val hitLeft = leftDist <= geom.stickRadius * 1.25f
        val hitRight = rightDist <= geom.stickRadius * 1.25f
        if (hitLeft || hitRight) {
            val left = when {
                hitLeft && !hitRight -> true
                hitRight && !hitLeft -> false
                else -> leftDist <= rightDist
            }
            val kind = if (left) PointerKind.LEFT_STICK else PointerKind.RIGHT_STICK
            if (pointerKinds.values.any { it == kind }) return
            pointerKinds[pointerId] = kind
            if (left) eng.onStick(pointerId, true, (x - geom.leftX) / geom.stickRadius, (y - geom.leftY) / geom.stickRadius, true)
            else eng.onStick(pointerId, false, (x - geom.rightX) / geom.stickRadius, (y - geom.rightY) / geom.stickRadius, true)
        }
    }

    private fun handleEditTouch(event: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return false
        val geom = computeGeometry(w, h)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y
                var best: String? = null
                var bestDist = Float.MAX_VALUE
                for ((cluster, anchor) in geom.anchors) {
                    val d = hypot((x - anchor.first).toDouble(), (y - anchor.second).toDouble()).toFloat()
                    if (d < bestDist) {
                        bestDist = d
                        best = cluster
                    }
                }
                if (best != null && bestDist <= 60f * geom.u) {
                    dragCluster = best
                    dragStartX = x
                    dragStartY = y
                    dragBaseOffset = currentOffset(best)
                    previewOffsets = config.layoutOffsets.toMutableMap()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val cluster = dragCluster ?: return true
                val dx = ((event.x - dragStartX) / w + dragBaseOffset.dx).coerceIn(-0.35f, 0.35f)
                val dy = ((event.y - dragStartY) / h + dragBaseOffset.dy).coerceIn(-0.35f, 0.35f)
                previewOffsets?.set(cluster, ControlOffset(dx, dy))
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragCluster != null) {
                    dragCluster = null
                    onOffsetsEdited?.invoke(previewOffsets?.toMap() ?: emptyMap())
                    invalidate()
                }
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val geom = computeGeometry(w, h)
        val eng = engine

        if (!transparent) canvas.drawColor(android.graphics.Color.BLACK)

        val state = eng?.currentState()
        val reactive = if (state != null && !state.isNeutral) 1f else 0f
        val accent = if (theme.rgbLighting) RgbEngine.colorAt(rgb, theme, rgbTimeMs, reactive) else theme.accent

        // Shoulders
        for (s in geom.shoulders) {
            val pressed = eng?.isSlotPressed(s.slot) == true
            val rect = s.rect
            val radius = rect.height() * 0.34f
            fillPaint.style = Paint.Style.FILL
            fillPaint.color = intColor(
                if (pressed) RgbEngine.withAlpha(accent, theme.buttonOpacity)
                else RgbEngine.withAlpha(theme.panel, theme.buttonOpacity)
            )
            if (theme.glow) {
                fillPaint.setShadowLayer(geom.u * 2.8f, 0f, 0f, intColor(RgbEngine.withAlpha(accent, 0.58f)))
            }
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            fillPaint.clearShadowLayer()
            strokePaint.color = intColor(
                if (pressed) RgbEngine.withAlpha(contrastText(accent), 0.55f) else RgbEngine.withAlpha(theme.textColor, 0.24f)
            )
            strokePaint.strokeWidth = 1.35f * geom.u
            canvas.drawRoundRect(rect, radius, radius, strokePaint)
            textPaint.color = intColor(if (pressed) contrastText(accent) else theme.textColor)
            textPaint.textSize = rect.height() * 0.45f
            drawCenteredText(canvas, buttonLabel(config.layout, s.slot), rect.centerX(), rect.centerY(), textPaint)
        }

        // D-pad
        drawDpad(canvas, geom, eng?.visualDpadMask() ?: 0, accent)

        // Sticks
        drawStick(canvas, geom.leftX, geom.leftY, geom.stickRadius, geom, true, eng, accent)
        drawStick(canvas, geom.rightX, geom.rightY, geom.stickRadius, geom, false, eng, accent)

        // Face buttons
        for (f in geom.face) {
            val pressed = eng?.isSlotPressed(f.slot) == true
            val color = faceColor(f.slot)
            val radius = geom.btnRadius * if (pressed) 1.06f else 1f
            if (theme.glow) {
                fillPaint.color = intColor(RgbEngine.withAlpha(accent, if (pressed) 0.24f else 0.075f))
                fillPaint.setShadowLayer(geom.u * 3f, 0f, 0f, intColor(RgbEngine.withAlpha(accent, 0.68f)))
                canvas.drawCircle(f.x, f.y, radius, fillPaint)
                fillPaint.clearShadowLayer()
            }
            if (config.layout == LayoutType.PLAYSTATION) {
                if (theme.glow) {
                    strokePaint.setShadowLayer(geom.u * 2.4f, 0f, 0f, intColor(RgbEngine.withAlpha(accent, 0.72f)))
                }
                drawPlayStationSymbol(canvas, f, radius, color, pressed, accent)
                strokePaint.clearShadowLayer()
            } else {
                fillPaint.color = intColor(RgbEngine.withAlpha(if (pressed) accent else color, theme.buttonOpacity))
                if (theme.glow) {
                    fillPaint.setShadowLayer(geom.u * 2.8f, 0f, 0f, intColor(RgbEngine.withAlpha(accent, 0.62f)))
                }
                canvas.drawCircle(f.x, f.y, radius, fillPaint)
                fillPaint.clearShadowLayer()
                strokePaint.strokeWidth = 0.9f * geom.u
                strokePaint.color = intColor(RgbEngine.withAlpha(color, if (pressed) 0.85f else 0.42f))
                canvas.drawCircle(f.x, f.y, radius, strokePaint)
                textPaint.color = intColor(0xFF000000L)
                textPaint.textSize = radius * 0.82f
                drawCenteredText(canvas, buttonLabel(config.layout, f.slot), f.x, f.y, textPaint)
            }
        }

        // Center capsules
        for (c in geom.centers) {
            val pressed = eng?.isSlotPressed(c.slot) == true
            val rect = c.rect
            val radius = rect.height() * 0.5f
            fillPaint.color = intColor(if (pressed) RgbEngine.withAlpha(accent, theme.buttonOpacity) else RgbEngine.withAlpha(theme.panel, theme.buttonOpacity))
            if (theme.glow) {
                fillPaint.setShadowLayer(geom.u * 2.8f, 0f, 0f, intColor(RgbEngine.withAlpha(accent, 0.58f)))
            }
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            fillPaint.clearShadowLayer()
            strokePaint.strokeWidth = 0.85f * geom.u
            strokePaint.color = intColor(
                if (pressed) RgbEngine.withAlpha(contrastText(accent), 0.45f) else RgbEngine.withAlpha(theme.textColor, 0.25f)
            )
            canvas.drawRoundRect(rect, radius, radius, strokePaint)
            val label = when (c.slot) {
                ButtonSlot.SELECT -> "SELECT"
                ButtonSlot.START -> "START"
                else -> "HOME"
            }
            textPaint.color = intColor(
                when {
                    editMode -> accent
                    pressed -> contrastText(accent)
                    else -> RgbEngine.withAlpha(theme.textColor, 0.86f)
                }
            )
            textPaint.textSize = rect.height() * 0.56f
            val maxTextWidth = rect.width() * 0.82f
            val measuredWidth = textPaint.measureText(label)
            if (measuredWidth > maxTextWidth) {
                textPaint.textSize *= maxTextWidth / measuredWidth
            }
            drawCenteredText(canvas, label, rect.centerX(), rect.centerY(), textPaint)
        }

        if (editMode) drawEditOverlay(canvas, geom, accent)
    }

    private fun drawDpad(canvas: Canvas, geom: Geometry, mask: Int, accent: Long) {
        val cx = geom.dpadCx
        val cy = geom.dpadCy
        val half = geom.dpadHalf
        val directions = listOf(
            0f to PadButton.DPAD_UP,
            90f to PadButton.DPAD_RIGHT,
            180f to PadButton.DPAD_DOWN,
            270f to PadButton.DPAD_LEFT
        )
        for ((rotation, direction) in directions) {
            val highlighted = mask and direction != 0
            fillPaint.color = intColor(RgbEngine.withAlpha(if (highlighted) accent else theme.panel, 0.96f))
            strokePaint.color = intColor(
                RgbEngine.withAlpha(if (highlighted) accent else theme.dpadColor, if (highlighted) 0.96f else 0.84f)
            )
            canvas.save()
            canvas.rotate(rotation, cx, cy)
            path.reset()
            val corner = half * 0.035f
            path.moveTo(cx - half * 0.46f + corner, cy - half)
            path.lineTo(cx + half * 0.46f - corner, cy - half)
            path.quadTo(cx + half * 0.46f, cy - half, cx + half * 0.46f, cy - half + corner)
            path.lineTo(cx + half * 0.46f, cy - half * 0.55f)
            path.quadTo(cx + half * 0.46f, cy - half * 0.50f, cx + half * 0.42f, cy - half * 0.46f)
            path.lineTo(cx + half * 0.09f, cy - half * 0.10f)
            path.quadTo(cx, cy - half * 0.015f, cx - half * 0.09f, cy - half * 0.10f)
            path.lineTo(cx - half * 0.42f, cy - half * 0.46f)
            path.quadTo(cx - half * 0.46f, cy - half * 0.50f, cx - half * 0.46f, cy - half * 0.55f)
            path.lineTo(cx - half * 0.46f, cy - half + corner)
            path.quadTo(cx - half * 0.46f, cy - half, cx - half * 0.46f + corner, cy - half)
            path.close()

            fillPaint.style = Paint.Style.FILL
            if (theme.glow && highlighted) {
                fillPaint.setShadowLayer(
                    geom.u * 3.2f,
                    0f,
                    0f,
                    intColor(RgbEngine.withAlpha(accent, 0.88f))
                )
            }
            canvas.drawPath(path, fillPaint)
            fillPaint.clearShadowLayer()
            strokePaint.strokeWidth = geom.u * 0.9f
            canvas.drawPath(path, strokePaint)
            canvas.restore()
        }
    }

    private fun drawPlayStationSymbol(
        canvas: Canvas,
        face: FaceGeom,
        radius: Float,
        color: Long,
        pressed: Boolean,
        accent: Long
    ) {
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeWidth = radius * if (pressed) 0.22f else 0.16f
        strokePaint.color = intColor(RgbEngine.withAlpha(if (pressed) accent else color, theme.buttonOpacity))
        val symbolRadius = radius * 0.68f
        when (face.slot) {
            ButtonSlot.EAST -> canvas.drawCircle(face.x, face.y, symbolRadius * 0.78f, strokePaint)
            ButtonSlot.WEST -> {
                val side = symbolRadius * 1.28f
                val rect = RectF(face.x - side / 2f, face.y - side / 2f, face.x + side / 2f, face.y + side / 2f)
                canvas.drawRoundRect(rect, side * 0.08f, side * 0.08f, strokePaint)
            }
            ButtonSlot.NORTH -> {
                path.reset()
                path.moveTo(face.x, face.y - symbolRadius)
                path.lineTo(face.x + symbolRadius * 0.86f, face.y + symbolRadius * 0.62f)
                path.lineTo(face.x - symbolRadius * 0.86f, face.y + symbolRadius * 0.62f)
                path.close()
                canvas.drawPath(path, strokePaint)
            }
            ButtonSlot.SOUTH -> {
                canvas.drawLine(face.x - symbolRadius * 0.60f, face.y - symbolRadius * 0.60f, face.x + symbolRadius * 0.60f, face.y + symbolRadius * 0.60f, strokePaint)
                canvas.drawLine(face.x + symbolRadius * 0.60f, face.y - symbolRadius * 0.60f, face.x - symbolRadius * 0.60f, face.y + symbolRadius * 0.60f, strokePaint)
            }
            else -> Unit
        }
        strokePaint.style = Paint.Style.STROKE
    }

    private fun drawStick(
        canvas: Canvas, cx: Float, cy: Float, radius: Float, geom: Geometry,
        left: Boolean, eng: ControllerInputEngine?, accent: Long
    ) {
        val visual = eng?.visualStick(left) ?: (0f to 0f)
        val active = abs(visual.first) > 0.001f || abs(visual.second) > 0.001f
        val state = eng?.currentState()
        val held = if (left) state?.let { it.lx != 0 || it.ly != 0 } == true else state?.let { it.rx != 0 || it.ry != 0 } == true
        val highlighted = active || held
        fillPaint.color = intColor(RgbEngine.withAlpha(theme.stickBase, 0.94f))
        if (theme.glow) {
            fillPaint.setShadowLayer(
                geom.u * if (highlighted) 3.2f else 2.4f,
                0f,
                0f,
                intColor(RgbEngine.withAlpha(accent, if (highlighted) 0.78f else 0.48f))
            )
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.clearShadowLayer()
        strokePaint.strokeWidth = if (highlighted) 2.1f * geom.u else 1.4f * geom.u
        strokePaint.color = intColor(if (highlighted) accent else RgbEngine.withAlpha(theme.textColor, 0.24f))
        canvas.drawCircle(cx, cy, radius, strokePaint)
        val kx = cx + visual.first * radius * 0.50f
        val ky = cy + visual.second * radius * 0.50f
        val knobR = radius * 0.46f
        fillPaint.color = intColor(RgbEngine.withAlpha(theme.stickKnob, 0.96f))
        if (theme.glow) {
            fillPaint.setShadowLayer(geom.u * 2.4f, 0f, 0f, intColor(RgbEngine.withAlpha(accent, 0.68f)))
        }
        canvas.drawCircle(kx, ky, knobR, fillPaint)
        fillPaint.clearShadowLayer()
        strokePaint.strokeWidth = 1.2f * geom.u
        strokePaint.color = intColor(RgbEngine.withAlpha(contrastText(theme.stickKnob), 0.30f))
        canvas.drawCircle(kx, ky, knobR, strokePaint)
    }

    private fun drawEditOverlay(canvas: Canvas, geom: Geometry, accent: Long) {
        val u = geom.u
        strokePaint.strokeWidth = 1.8f * u
        strokePaint.color = intColor(RgbEngine.withAlpha(accent, 0.80f))
        val pad = 2.2f * u
        val active = dragCluster

        // D-pad bounds
        strokePaint.color = intColor(RgbEngine.withAlpha(accent, if (active == ControllerConfig.CLUSTER_DPAD) 1f else 0.55f))
        canvas.drawCircle(geom.dpadCx, geom.dpadCy, geom.dpadHalf + pad, strokePaint)
        // Face bounds
        strokePaint.color = intColor(RgbEngine.withAlpha(accent, if (active == ControllerConfig.CLUSTER_FACE) 1f else 0.55f))
        val fr = geom.faceSpread + geom.btnRadius + pad
        canvas.drawCircle(geom.faceCx, geom.faceCy, fr, strokePaint)
        // Stick bounds
        strokePaint.color = intColor(RgbEngine.withAlpha(accent, if (active == ControllerConfig.CLUSTER_LEFT_STICK) 1f else 0.55f))
        canvas.drawCircle(geom.leftX, geom.leftY, geom.stickRadius + pad, strokePaint)
        strokePaint.color = intColor(RgbEngine.withAlpha(accent, if (active == ControllerConfig.CLUSTER_RIGHT_STICK) 1f else 0.55f))
        canvas.drawCircle(geom.rightX, geom.rightY, geom.stickRadius + pad, strokePaint)
        // Center bounds
        val cLeft = geom.centers.minOf { it.rect.left } - pad
        val cRight = geom.centers.maxOf { it.rect.right } + pad
        val cTop = geom.centers.minOf { it.rect.top } - pad
        val cBottom = geom.centers.maxOf { it.rect.bottom } + pad
        strokePaint.color = intColor(RgbEngine.withAlpha(accent, if (active == ControllerConfig.CLUSTER_CENTER) 1f else 0.55f))
        canvas.drawRoundRect(RectF(cLeft, cTop, cRight, cBottom), 4f * u, 4f * u, strokePaint)
        // Shoulders bounds
        val sLeft = geom.shoulders.minOf { it.rect.left } - pad
        val sRightL = geom.shoulders[0].rect.right + pad
        val sTop = geom.shoulders.minOf { it.rect.top } - pad
        val sBottom = geom.shoulders.maxOf { it.rect.bottom } + pad
        strokePaint.color = intColor(RgbEngine.withAlpha(accent, if (active == ControllerConfig.CLUSTER_SHOULDERS) 1f else 0.55f))
        canvas.drawRoundRect(RectF(sLeft, sTop, sRightL, sBottom), 4f * u, 4f * u, strokePaint)

        textPaint.color = intColor(accent)
        textPaint.textSize = 3.1f * u
        drawCenteredText(canvas, "D-PAD", geom.dpadCx, geom.dpadCy, textPaint)
        drawCenteredText(canvas, "FACE", geom.faceCx, geom.faceCy, textPaint)
        drawCenteredText(canvas, "L STICK", geom.leftX, geom.leftY, textPaint)
        drawCenteredText(canvas, "R STICK", geom.rightX, geom.rightY, textPaint)
    }

    private fun faceColor(slot: ButtonSlot): Long = when (slot) {
        ButtonSlot.SOUTH -> theme.faceSouth
        ButtonSlot.EAST -> theme.faceEast
        ButtonSlot.WEST -> theme.faceWest
        ButtonSlot.NORTH -> theme.faceNorth
        else -> theme.panel
    }

    private fun intColor(argb: Long): Int = (argb and 0xFFFFFFFFL).toInt()

    private fun contrastText(bg: Long): Long {
        val r = RgbEngine.red(bg)
        val g = RgbEngine.green(bg)
        val b = RgbEngine.blue(bg)
        val luma = 0.299 * r + 0.587 * g + 0.114 * b
        return if (luma > 150.0) 0xFF08111C else 0xFFF7FAFF
    }

    private fun drawCenteredText(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint)
    }
}

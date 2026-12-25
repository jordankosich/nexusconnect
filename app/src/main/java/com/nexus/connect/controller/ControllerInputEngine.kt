package com.nexus.connect.controller

import com.nexus.connect.shared_protocol.PadButton
import com.nexus.connect.shared_protocol.PadState
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Multi-touch controller engine independent of the Android view.
 *
 * Every pointer id is tracked independently:
 *  - a button pointer owns exactly one visual ButtonSlot,
 *  - a d-pad pointer holds one cardinal direction,
 *  - a stick pointer owns one of the two analog sticks.
 * Multiple buttons and sticks can therefore be active at once.
 */
class ControllerInputEngine {
    var config: ControllerConfig = ControllerConfig()

    /** Called whenever the canonical output changes (also on analog motion). */
    var onStateChanged: ((PadState) -> Unit)? = null

    /** Called on a fresh digital press for optional haptic feedback. */
    var onDigitalPress: (() -> Unit)? = null

    private val buttonCounts = IntArray(ButtonSlot.entries.size)
    private val pointerButtons = HashMap<Int, ButtonSlot>()
    private val pointerDpad = HashMap<Int, Int>()
    private val stickOwner = intArrayOf(-1, -1)
    private val stickRawX = FloatArray(2)
    private val stickRawY = FloatArray(2)
    private val stickActive = BooleanArray(2)
    private var lastState = PadState()

    fun updateConfig(newConfig: ControllerConfig) {
        config = newConfig
        emit(force = true)
    }

    fun onButtonDown(pointerId: Int, slot: ButtonSlot): Boolean {
        if (pointerButtons[pointerId] == slot) return false
        detachPointer(pointerId)
        pointerButtons[pointerId] = slot
        buttonCounts[slot.ordinal]++
        if (buttonCounts[slot.ordinal] == 1) onDigitalPress?.invoke()
        emit()
        return true
    }

    fun onButtonUp(pointerId: Int, slot: ButtonSlot? = null) {
        val held = pointerButtons[pointerId] ?: return
        if (slot != null && held != slot) return
        pointerButtons.remove(pointerId)
        if (buttonCounts[held.ordinal] > 0) buttonCounts[held.ordinal]--
        emit()
    }

    /** dx/dy are relative to the d-pad centre in multiples of its half-size. */
    fun onDpad(pointerId: Int, active: Boolean, dx: Float, dy: Float) {
        if (!active) {
            if (pointerDpad.remove(pointerId) == null) return
            emit()
            return
        }
        val threshold = 0.24f
        val mask = if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
            when {
                dx < -threshold -> PadButton.DPAD_LEFT
                dx > threshold -> PadButton.DPAD_RIGHT
                else -> 0
            }
        } else {
            when {
                dy < -threshold -> PadButton.DPAD_UP
                dy > threshold -> PadButton.DPAD_DOWN
                else -> 0
            }
        }
        val previous = pointerDpad.put(pointerId, mask)
        if (previous != mask) {
            if (previous == 0 || previous == null) {
                if (mask != 0) onDigitalPress?.invoke()
            }
            emit()
        }
    }

    /**
     * dxNorm/dyNorm are touch offsets divided by the stick radius. The engine
     * applies radial clamping (to a unit disc), dead zone and sensitivity.
     */
    fun onStick(pointerId: Int, left: Boolean, dxNorm: Float, dyNorm: Float, active: Boolean) {
        val index = if (left) 0 else 1
        if (!active) {
            if (stickOwner[index] == pointerId) {
                stickOwner[index] = -1
                stickActive[index] = false
                stickRawX[index] = 0f
                stickRawY[index] = 0f
                emit()
            }
            return
        }
        if (stickOwner[index] != pointerId) {
            // A pointer can own only one control, and one stick only one pointer.
            detachPointer(pointerId)
            val previousOwner = stickOwner[index]
            if (previousOwner >= 0) detachPointer(previousOwner)
            stickOwner[index] = pointerId
        }
        stickActive[index] = true
        stickRawX[index] = dxNorm
        stickRawY[index] = dyNorm
        emit()
    }

    fun releasePointer(pointerId: Int) {
        var changed = false
        val button = pointerButtons.remove(pointerId)
        if (button != null) {
            if (buttonCounts[button.ordinal] > 0) buttonCounts[button.ordinal]--
            changed = true
        }
        if (pointerDpad.remove(pointerId) != null) changed = true
        for (index in 0..1) {
            if (stickOwner[index] == pointerId) {
                stickOwner[index] = -1
                stickActive[index] = false
                stickRawX[index] = 0f
                stickRawY[index] = 0f
                changed = true
            }
        }
        if (changed) emit()
    }

    private fun detachPointer(pointerId: Int) {
        pointerButtons.remove(pointerId)?.let { if (buttonCounts[it.ordinal] > 0) buttonCounts[it.ordinal]-- }
        pointerDpad.remove(pointerId)
        for (index in 0..1) {
            if (stickOwner[index] == pointerId) {
                stickOwner[index] = -1
                stickActive[index] = false
                stickRawX[index] = 0f
                stickRawY[index] = 0f
            }
        }
    }

    fun reset() {
        buttonCounts.fill(0)
        pointerButtons.clear()
        pointerDpad.clear()
        stickOwner.fill(-1)
        stickActive.fill(false)
        stickRawX.fill(0f)
        stickRawY.fill(0f)
        emit(force = true)
    }

    fun isSlotPressed(slot: ButtonSlot): Boolean = buttonCounts[slot.ordinal] > 0

    /** Union of d-pad pointer directions; opposing directions cancel. */
    private fun combinedDpadMask(): Int {
        var mask = 0
        for (value in pointerDpad.values) mask = mask or value
        val lr = PadButton.DPAD_LEFT or PadButton.DPAD_RIGHT
        val ud = PadButton.DPAD_UP or PadButton.DPAD_DOWN
        if ((mask and lr) == lr) mask = mask and lr.inv()
        if ((mask and ud) == ud) mask = mask and ud.inv()
        return mask
    }

    fun visualDpadMask(): Int {
        val mask = combinedDpadMask()
        return when {
            mask and PadButton.DPAD_UP != 0 -> PadButton.DPAD_UP
            mask and PadButton.DPAD_DOWN != 0 -> PadButton.DPAD_DOWN
            mask and PadButton.DPAD_LEFT != 0 -> PadButton.DPAD_LEFT
            mask and PadButton.DPAD_RIGHT != 0 -> PadButton.DPAD_RIGHT
            else -> 0
        }
    }

    /** Raw clamped throw for drawing the knob (no dead zone). */
    fun visualStick(left: Boolean): Pair<Float, Float> {
        val index = if (left) 0 else 1
        if (!stickActive[index]) return 0f to 0f
        val dx = stickRawX[index]
        val dy = stickRawY[index]
        val mag = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (mag <= 1f) return dx to dy
        return (dx / mag) to (dy / mag)
    }

    fun currentState(): PadState = computeState()

    private fun emit(force: Boolean = false) {
        val state = computeState()
        if (force || state != lastState) {
            lastState = state
            onStateChanged?.invoke(state)
        }
    }

    private fun computeState(): PadState {
        var buttons = 0
        for (slot in ButtonSlot.entries) {
            if (buttonCounts[slot.ordinal] > 0) {
                buttons = buttons or (config.mapping[slot.key] ?: slot.canonical.bit)
            }
        }
        buttons = buttons or combinedDpadMask()

        val triggerScale = config.triggerSensitivity.coerceIn(0.25f, 1.5f)
        val analogL2 = if (buttonCounts[ButtonSlot.L2.ordinal] > 0 &&
            (config.mapping[ButtonSlot.L2.key] ?: ButtonSlot.L2.canonical.bit) == CanonicalButton.L2.bit) {
            (32767f * triggerScale).roundToInt().coerceIn(0, 32767)
        } else 0
        val analogR2 = if (buttonCounts[ButtonSlot.R2.ordinal] > 0 &&
            (config.mapping[ButtonSlot.R2.key] ?: ButtonSlot.R2.canonical.bit) == CanonicalButton.R2.bit) {
            (32767f * triggerScale).roundToInt().coerceIn(0, 32767)
        } else 0

        val left = applyStick(0, config.leftDeadZone, config.sensitivity)
        val right = applyStick(1, config.rightDeadZone, config.sensitivity)
        return PadState(
            buttons = buttons and PadButton.ALL,
            lx = left.first, ly = left.second,
            rx = right.first, ry = right.second,
            lt = analogL2, rt = analogR2
        )
    }

    private fun applyStick(index: Int, deadZone: Float, sensitivity: Float): Pair<Int, Int> {
        if (!stickActive[index]) return 0 to 0
        var x = stickRawX[index]
        var y = stickRawY[index]
        val mag = hypot(x.toDouble(), y.toDouble()).toFloat()
        if (mag <= 0.0001f) return 0 to 0
        val clampedMag = mag.coerceAtMost(1f)
        val dz = deadZone.coerceIn(0f, 0.6f)
        if (clampedMag <= dz) return 0 to 0
        val scaled = (((clampedMag - dz) / (1f - dz)) * sensitivity.coerceIn(0.25f, 1.5f)).coerceIn(0f, 1f)
        x = x / mag * scaled
        y = y / mag * scaled
        return (x * 32767f).roundToInt().coerceIn(-32768, 32767) to
            (y * 32767f).roundToInt().coerceIn(-32768, 32767)
    }
}

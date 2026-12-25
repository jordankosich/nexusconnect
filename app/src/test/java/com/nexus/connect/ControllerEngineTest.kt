package com.nexus.connect

import com.nexus.connect.controller.ButtonSlot
import com.nexus.connect.controller.CanonicalButton
import com.nexus.connect.controller.ControllerConfig
import com.nexus.connect.controller.ControllerInputEngine
import com.nexus.connect.shared_protocol.PadButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerEngineTest {
    @Test
    fun simultaneousButtonsAndMultiPointerCounts() {
        val engine = ControllerInputEngine()
        var presses = 0
        engine.onDigitalPress = { presses++ }
        assertTrue(engine.onButtonDown(1, ButtonSlot.SOUTH))
        assertTrue(engine.onButtonDown(2, ButtonSlot.EAST))
        assertTrue(engine.onButtonDown(3, ButtonSlot.R1))
        var state = engine.currentState()
        assertEquals(PadButton.SOUTH or PadButton.EAST or PadButton.R1, state.buttons)
        assertEquals(3, presses)

        // Two fingers holding the same slot keep it pressed until both lift.
        assertTrue(engine.onButtonDown(4, ButtonSlot.SOUTH))
        assertFalse(engine.onButtonDown(4, ButtonSlot.SOUTH))
        engine.onButtonUp(1, ButtonSlot.SOUTH)
        assertTrue(engine.isSlotPressed(ButtonSlot.SOUTH))
        assertEquals(PadButton.SOUTH or PadButton.EAST or PadButton.R1, engine.currentState().buttons)
        engine.onButtonUp(4)
        assertFalse(engine.isSlotPressed(ButtonSlot.SOUTH))
        assertEquals(PadButton.EAST or PadButton.R1, engine.currentState().buttons)
        // Lifting an unowned pointer is a no-op.
        engine.onButtonUp(99)
        assertEquals(PadButton.EAST or PadButton.R1, engine.currentState().buttons)
    }

    @Test
    fun remappingChangesCanonicalOutputBits() {
        val mapping = ControllerConfig.defaultMapping() + mapOf(
            ButtonSlot.SOUTH.key to CanonicalButton.NORTH.bit,
            ButtonSlot.EAST.key to CanonicalButton.SOUTH.bit
        )
        val engine = ControllerInputEngine()
        engine.updateConfig(ControllerConfig(mapping = mapping))
        engine.onButtonDown(1, ButtonSlot.SOUTH)
        engine.onButtonDown(2, ButtonSlot.EAST)
        assertEquals(PadButton.NORTH or PadButton.SOUTH, engine.currentState().buttons)
        engine.releasePointer(1)
        assertEquals(PadButton.SOUTH, engine.currentState().buttons)
    }

    @Test
    fun stickDeadZoneSensitivityAndRadialClamp() {
        val engine = ControllerInputEngine()
        engine.updateConfig(ControllerConfig(leftDeadZone = 0.2f, rightDeadZone = 0.1f, sensitivity = 1f))

        engine.onStick(1, true, 0.15f, 0f, true)
        assertEquals(0, engine.currentState().lx)
        assertEquals(0, engine.currentState().ly)

        engine.onStick(1, true, 1f, 0f, true)
        assertEquals(32767, engine.currentState().lx)
        assertEquals(0, engine.currentState().ly)

        // Beyond the unit circle the vector is clamped radially, not squared off.
        engine.onStick(1, true, 2f, 2f, true)
        val diagonal = engine.currentState()
        assertTrue("lx=${diagonal.lx}", diagonal.lx in 23169..23171)
        assertTrue("ly=${diagonal.ly}", diagonal.ly in 23169..23171)
        val visual = engine.visualStick(true)
        assertEquals(0.7071f, visual.first, 0.002f)
        assertEquals(0.7071f, visual.second, 0.002f)

        engine.onStick(1, true, 0f, 0f, false)
        assertEquals(0, engine.currentState().lx)
        assertEquals(0, engine.currentState().ly)

        // Right stick uses its own configured dead zone.
        engine.onStick(2, false, 0f, 0.05f, true)
        assertEquals(0, engine.currentState().ry)
        engine.onStick(2, false, 0f, -1f, true)
        assertEquals(-32767, engine.currentState().ry)
    }

    @Test
    fun sensitivityScalesStickThrow() {
        val engine = ControllerInputEngine()
        engine.updateConfig(ControllerConfig(leftDeadZone = 0f, sensitivity = 0.5f))
        engine.onStick(1, true, 1f, 0f, true)
        assertEquals(16384, engine.currentState().lx)
        engine.updateConfig(ControllerConfig(leftDeadZone = 0f, sensitivity = 1.5f))
        // Dead-zone/sensitivity changes are reflected immediately for held sticks.
        assertEquals(32767, engine.currentState().lx)
    }

    @Test
    fun triggerSensitivityDrivesAnalogTriggersAndDigitalBits() {
        val engine = ControllerInputEngine()
        engine.updateConfig(ControllerConfig(triggerSensitivity = 0.4f))
        engine.onButtonDown(1, ButtonSlot.L2)
        var state = engine.currentState()
        assertEquals(PadButton.L2, state.buttons and PadButton.L2)
        assertEquals(13107, state.lt)
        assertEquals(0, state.rt)

        engine.onButtonDown(2, ButtonSlot.R2)
        state = engine.currentState()
        assertEquals(PadButton.L2 or PadButton.R2, state.buttons and (PadButton.L2 or PadButton.R2))
        assertEquals(13107, state.rt)

        engine.updateConfig(ControllerConfig(triggerSensitivity = 1.5f))
        state = engine.currentState()
        assertEquals(32767, state.lt)
        assertEquals(32767, state.rt)
        assertEquals(0, state.lx)
    }

    @Test
    fun dpadSelectsOneCardinalDirectionAndRejectsOpposites() {
        val engine = ControllerInputEngine()
        engine.onDpad(1, true, -0.8f, -0.4f)
        assertEquals(PadButton.DPAD_LEFT, engine.currentState().buttons)
        assertEquals(PadButton.DPAD_LEFT, engine.visualDpadMask())

        engine.onDpad(1, true, 0.4f, -0.8f)
        assertEquals(PadButton.DPAD_UP, engine.currentState().buttons)
        engine.onDpad(1, true, 0.8f, 0.8f)
        assertEquals(PadButton.DPAD_DOWN, engine.currentState().buttons)
        engine.onDpad(1, true, 0f, 0f)
        assertEquals(0, engine.currentState().buttons)
        engine.onDpad(1, false, 0f, 0f)
        assertEquals(0, engine.currentState().buttons)

        // Opposite direction pointers cancel rather than pressing both.
        engine.onDpad(1, true, -0.9f, 0f)
        engine.onDpad(2, true, 0.9f, 0f)
        val mask = engine.currentState().buttons
        assertFalse((mask and PadButton.DPAD_LEFT != 0) && (mask and PadButton.DPAD_RIGHT != 0))
        assertFalse((mask and PadButton.DPAD_UP != 0) && (mask and PadButton.DPAD_DOWN != 0))
        engine.onDpad(3, true, 0f, -0.9f)
        assertEquals(PadButton.DPAD_UP, engine.visualDpadMask())
        engine.releasePointer(1)
        assertEquals(PadButton.DPAD_RIGHT or PadButton.DPAD_UP, engine.currentState().buttons)
    }

    @Test
    fun stickOwnershipMovesWhenAnotherPointerClaimsIt() {
        val engine = ControllerInputEngine()
        engine.updateConfig(ControllerConfig(leftDeadZone = 0f, rightDeadZone = 0f))
        engine.onStick(1, true, 0.4f, 0f, true)
        assertTrue(engine.currentState().lx in 13000..13200)
        engine.onStick(2, true, 1f, 0f, true)
        assertEquals(32767, engine.currentState().lx)
        // Old owner lifting must not release the stick now owned by pointer 2.
        engine.releasePointer(1)
        assertEquals(32767, engine.currentState().lx)
        engine.onStick(3, false, 1f, -1f, true)
        assertTrue(engine.currentState().rx in 23169..23171)
        assertEquals(-engine.currentState().rx, engine.currentState().ry)
        assertEquals(32767, engine.currentState().lx)
    }

    @Test
    fun resetReleasesEverythingAndNotifiesListener() {
        val engine = ControllerInputEngine()
        var states = 0
        engine.onStateChanged = { states++ }
        engine.updateConfig(ControllerConfig())
        engine.onButtonDown(1, ButtonSlot.NORTH)
        engine.onDpad(2, true, 0.9f, 0f)
        engine.onStick(3, true, 1f, 0f, true)
        engine.onStick(4, false, 0f, -1f, true)
        engine.onButtonDown(5, ButtonSlot.R2)
        val before = engine.currentState()
        assertFalse(before.isNeutral)
        val beforeStates = states
        engine.reset()
        assertTrue(engine.currentState().isNeutral)
        assertTrue(states > beforeStates)
        assertFalse(engine.isSlotPressed(ButtonSlot.NORTH))
        assertEquals(0, engine.visualDpadMask())
        assertEquals(0f, engine.visualStick(true).first)
    }
}

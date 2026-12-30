package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.database.GestureAction
import com.omgore.nirvanaspace.core.database.GestureProfile
import com.omgore.nirvanaspace.core.database.GestureSide
import com.omgore.nirvanaspace.core.database.GestureTrigger
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureConfigMappingTest {

    @Test
    fun updateAndReadGesture_updatesOnlyTargetTriggerAndSide() {
        val base = GestureProfile()
        val updated = base.updated(
            side = GestureSide.LEFT,
            trigger = GestureTrigger.DOUBLE_TAP,
            action = GestureAction.ACTIVATE_ASSISTANT
        )
        assertEquals(GestureAction.ACTIVATE_ASSISTANT, updated.actionFor(GestureSide.LEFT, GestureTrigger.DOUBLE_TAP))
        assertEquals(base.rightDoubleTap, updated.actionFor(GestureSide.RIGHT, GestureTrigger.DOUBLE_TAP))
        assertEquals(base.leftSingleTap, updated.actionFor(GestureSide.LEFT, GestureTrigger.SINGLE_TAP))
    }
}

package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Test

class SkiPanelLogicTest {
    @Test
    fun openPiste() {
        assertEquals(SkiPanelState.PisteOpen, SkiPanelLogic.openPiste(SkiPanelState.BottomCollapsed))
    }

    @Test
    fun closePisteOpensBottom() {
        assertEquals(SkiPanelState.BottomExpanded, SkiPanelLogic.closePisteAndOpenBottom(SkiPanelState.PisteOpen))
    }

    @Test
    fun collapseBottomKeepsPisteOpen() {
        assertEquals(SkiPanelState.PisteOpen, SkiPanelLogic.collapseBottom(SkiPanelState.PisteOpen))
    }
}

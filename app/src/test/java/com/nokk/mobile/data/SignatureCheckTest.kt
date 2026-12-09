package com.nokk.mobile.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureCheckTest {
    private val nokk = "ec1bad383ccf3b506292d83d3039ba2f3fb60da716594d5afb3ca23aced9d401"
    private val altra = "42392df5547e171be4e34aa0e40d73b0ad387a389fce3db8bd6e0d86df9c4e22"

    @Test
    fun stessaFirmaVaBene() {
        assertTrue(sameSignature(listOf(nokk), listOf(nokk)))
    }

    @Test
    fun chiaveDiversaVieneRifiutata() {
        assertFalse(sameSignature(listOf(nokk), listOf(altra)))
    }

    @Test
    fun elencoVuotoVieneRifiutato() {
        assertFalse(sameSignature(emptyList(), listOf(nokk)))
        assertFalse(sameSignature(listOf(nokk), emptyList()))
    }

    @Test
    fun firmaDoppiaConfrontaITutti() {
        assertTrue(sameSignature(listOf(nokk, altra), listOf(altra, nokk)))
        assertFalse(sameSignature(listOf(nokk, altra), listOf(nokk)))
    }
}

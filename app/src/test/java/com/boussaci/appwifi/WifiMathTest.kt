package com.boussaci.appwifi

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiMathTest {

    @Test
    fun bandOf_detecteLesBandes() {
        assertEquals("2,4 GHz", WifiMath.bandOf(2437))
        assertEquals("5 GHz", WifiMath.bandOf(5180))
        assertEquals("6 GHz", WifiMath.bandOf(5975))
    }

    @Test
    fun channelOf_donneLeCanal() {
        assertEquals(1, WifiMath.channelOf(2412))
        assertEquals(14, WifiMath.channelOf(2484))
        assertEquals(36, WifiMath.channelOf(5180))
        assertEquals(1, WifiMath.channelOf(5955))
        assertEquals(0, WifiMath.channelOf(1000))
    }

    @Test
    fun signalPercent_borneEntre0Et100() {
        assertEquals(100, WifiMath.signalPercent(-40))
        assertEquals(50, WifiMath.signalPercent(-75))
        assertEquals(0, WifiMath.signalPercent(-110))
    }
}

package com.boussaci.appwifi

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceGuesserTest {

    @Test
    fun devineLeTelephoneDepuisLeNom() {
        assertEquals(DeviceType.PHONE, DeviceGuesser.guessType("iPhone-de-Ali", "00:11:22:33:44:55"))
    }

    @Test
    fun devineLaTvDepuisLeNom() {
        assertEquals(DeviceType.TV, DeviceGuesser.guessType("LivingRoomTV", "00:11:22:33:44:55"))
    }

    @Test
    fun devineUnTelephoneAvecMacPrivee() {
        assertEquals(DeviceType.PHONE_RANDOM_MAC, DeviceGuesser.guessType(null, "02:11:22:33:44:55"))
    }

    @Test
    fun devineUnIphoneDepuisLesPorts() {
        assertEquals(DeviceType.IPHONE, DeviceGuesser.guessType(null, "00:11:22:33:44:55", listOf(62078)))
    }

    @Test
    fun appareilInconnuSansIndice() {
        assertEquals(DeviceType.UNKNOWN, DeviceGuesser.guessType(null, "00:11:22:33:44:55"))
    }
}

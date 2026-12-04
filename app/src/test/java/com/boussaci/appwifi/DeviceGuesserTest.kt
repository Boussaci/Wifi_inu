package com.boussaci.appwifi

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceGuesserTest {

    @Test
    fun devineLeTelephoneDepuisLeNom() {
        assertEquals("Téléphone", DeviceGuesser.guessType("iPhone-de-Ali", "00:11:22:33:44:55"))
    }

    @Test
    fun devineLaTvDepuisLeNom() {
        assertEquals("TV", DeviceGuesser.guessType("LivingRoomTV", "00:11:22:33:44:55"))
    }

    @Test
    fun devineUnTelephoneAvecMacPrivee() {
        assertEquals(
            "Téléphone probable (adresse MAC privée)",
            DeviceGuesser.guessType(null, "02:11:22:33:44:55")
        )
    }

    @Test
    fun devineUnIphoneDepuisLesPorts() {
        assertEquals("Téléphone iPhone (probable)", DeviceGuesser.guessType(null, "00:11:22:33:44:55", listOf(62078)))
    }

    @Test
    fun appareilInconnuSansIndice() {
        assertEquals("Appareil inconnu", DeviceGuesser.guessType(null, "00:11:22:33:44:55"))
    }
}

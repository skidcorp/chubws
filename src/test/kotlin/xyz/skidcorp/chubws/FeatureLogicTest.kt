package xyz.skidcorp.chubws

import xyz.skidcorp.chubws.features.notifications.BlockAlerts
import xyz.skidcorp.chubws.features.notifications.BlockAlerts.Alert
import xyz.skidcorp.chubws.features.render.BedTeams
import xyz.skidcorp.chubws.features.shop.BedwarsShop
import xyz.skidcorp.chubws.features.upgrades.BedwarsUpgradesService
import xyz.skidcorp.chubws.game.TeamColor.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** All fixtures here are synthetic, except the upgrade and trap names from PikaNetwork's guide. */
class FeatureLogicTest {
    @Test
    fun blockAlertsFireOncePerOccurrence() {
        val alerts = BlockAlerts()
        assertNull(alerts.update(11, 11, 10))
        assertEquals(Alert.LOW, alerts.update(10, 10, 10))
        assertNull(alerts.update(9, 9, 10))
        assertNull(alerts.update(0, 9, 10), "switched to a sword")
        assertNull(alerts.update(1, 1, 10))
        assertEquals(Alert.OUT, alerts.update(0, 0, 10))
        assertNull(alerts.update(0, 0, 10))
        assertNull(alerts.update(64, 64, 10))
        assertNull(alerts.update(0, 0, 10), "lost everything by dying")
    }

    @Test
    fun bedTeams() {
        assertEquals(RED, BedTeams.dominant(mapOf(RED to 8, WHITE to 4)))
        assertNull(BedTeams.dominant(mapOf(RED to 8, WHITE to 5)))
        assertNull(BedTeams.dominant(mapOf(RED to 3)))
        assertNull(BedTeams.dominant(emptyMap()))

        // Every base has the same white decoration, the white one has more of it
        val dyes = mapOf(
            "red" to mapOf(RED to 30, WHITE to 40),
            "blue" to mapOf(BLUE to 30, WHITE to 40, RED to 10),
            "white" to mapOf(WHITE to 70)
        )
        assertEquals(
            mapOf("red" to RED, "blue" to BLUE, "white" to WHITE),
            BedTeams.resolve(dyes.keys, emptySet(), emptyMap(), dyes, emptyMap())
        )

        // Players at the start beat dyed blocks, later sightings only fill gaps, the last bed gets the last team
        assertEquals(
            mapOf("a" to GREEN, "b" to BLUE, "c" to PINK, "d" to AQUA),
            BedTeams.resolve(
                setOf("a", "b", "c", "d"),
                setOf(GREEN, BLUE, PINK, AQUA),
                mapOf("a" to mapOf(GREEN to 5, BLUE to 1)),
                mapOf("a" to mapOf(BLUE to 20), "b" to mapOf(BLUE to 30, GRAY to 50)),
                mapOf("b" to mapOf(PINK to 9), "c" to mapOf(PINK to 5, AQUA to 4))
            )
        )

        // Not enough to go on
        assertEquals(
            emptyMap(),
            BedTeams.resolve(setOf("a", "b"), emptySet(), mapOf("a" to mapOf(RED to 1, BLUE to 1)), emptyMap(), mapOf("b" to mapOf(RED to 4)))
        )
    }

    @Test
    fun shopDetection() {
        assertTrue(BedwarsShop.isShopTitle("§8Item Shop"))
        assertFalse(BedwarsShop.isShopTitle("Large Chest"))
        assertTrue(BedwarsShop.hasPrice(listOf("", "§7Cost: §f4 Iron")))
        assertTrue(BedwarsShop.hasPrice(listOf("2 Diamonds")))
        assertFalse(BedwarsShop.hasPrice(listOf("Sharpness I", "+7 Attack Damage")))
        assertTrue(BedwarsShop.hasLeftClickAction(listOf("§eLeft-Click to buy")))
        assertFalse(BedwarsShop.hasLeftClickAction(listOf("Right-click to launch!")))
    }

    @Test
    fun upgradesAndTraps() {
        val service = BedwarsUpgradesService()
        listOf("Forge II", "Sharpened Swords I", "Heal Pool", "Forge I", "Escape Room", "Show Me Your Hands").forEach(service::purchase)
        fun lines() = service.getDisplayLines(shortNames = false, romanNumerals = true, hideWhenNone = true).map { listOfNotNull(it.text, it.level).joinToString(" ") }

        assertEquals(
            listOf("Upgrades:", "Sharpened Swords", "Forge II", "Heal Pool", "", "Traps:", "Escape Room", "Show Me Your Hands"),
            lines()
        )
        service.trapTriggered("escape room")
        assertEquals("Show Me Your Hands", lines().last())
        assertFalse("Escape Room" in lines())
        service.reset()
        assertTrue(lines().isEmpty())
    }
}

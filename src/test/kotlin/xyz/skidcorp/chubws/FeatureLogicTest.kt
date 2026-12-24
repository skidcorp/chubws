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

        assertEquals(
            mapOf("a" to RED, "b" to BLUE),
            BedTeams.resolve(
                mapOf("a" to mapOf(RED to 3, BLUE to 1), "tie" to mapOf(PINK to 1, GRAY to 1)),
                mapOf("a" to WHITE, "b" to BLUE, "c" to RED, "d" to AQUA, "e" to AQUA)
            )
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

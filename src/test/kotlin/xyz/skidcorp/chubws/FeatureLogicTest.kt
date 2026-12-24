package xyz.skidcorp.chubws

import xyz.skidcorp.chubws.features.notifications.BlockAlerts
import xyz.skidcorp.chubws.features.notifications.BlockAlerts.Alert
import xyz.skidcorp.chubws.features.render.BedEvidence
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

        // Every base has the same white wool, the white one has more of it
        val bases = evidence { wool.putAll(mapOf(
            "red" to mutableMapOf(RED to 30, WHITE to 40),
            "blue" to mutableMapOf(BLUE to 5, WHITE to 40, RED to 10),
            "white" to mutableMapOf(WHITE to 70),
            "few" to mutableMapOf(PINK to 4)
        )) }
        assertEquals(mapOf("red" to RED, "blue" to BLUE, "white" to WHITE), BedTeams.resolve(bases.wool.keys, emptySet(), bases))

        // The shopkeeper corrects wool, later sightings only fill gaps, the last bed gets the last team
        val mixed = evidence {
            keepers["a"] = mutableMapOf(GREEN to 4, YELLOW to 1)
            keepers["b"] = mutableMapOf(YELLOW to 1)
            wool["a"] = mutableMapOf(BLUE to 20)
            wool["b"] = mutableMapOf(BLUE to 30, GRAY to 50)
            sightings["c"] = mutableMapOf(PINK to 5, AQUA to 4)
        }
        assertEquals(
            mapOf("a" to GREEN, "b" to BLUE, "c" to PINK, "d" to AQUA),
            BedTeams.resolve(setOf("a", "b", "c", "d"), setOf(GREEN, BLUE, PINK, AQUA), mixed)
        )

        // Not enough to go on
        val unclear = evidence {
            spawns["a"] = mutableMapOf(RED to 1, BLUE to 1)
            sightings["b"] = mutableMapOf(RED to 4)
        }
        assertEquals(emptyMap(), BedTeams.resolve(setOf("a", "b"), emptySet(), unclear))
    }

    private fun evidence(fill: BedEvidence<String>.() -> Unit) = BedEvidence<String>().apply(fill)

    @Test
    fun shopkeeperColors() {
        assertEquals(RED, BedTeams.ofBoldName("§c§lITEM SHOP"))
        assertEquals(AQUA, BedTeams.ofBoldName("§r§b§lUpgrades§r"))
        assertNull(BedTeams.ofBoldName("§cAlex"))
        assertNull(BedTeams.ofBoldName("Villager"))

        // The game's own wool and chat colors
        assertEquals(RED, BedTeams.ofArmor(0x993333))
        assertEquals(BLUE, BedTeams.ofArmor(0x5555FF))
        assertEquals(GREEN, BedTeams.ofArmor(0x7FCC19))
        assertEquals(AQUA, BedTeams.ofArmor(0x4C7F99))
        assertEquals(PINK, BedTeams.ofArmor(0xF27FA5))
        assertEquals(WHITE, BedTeams.ofArmor(0xF0F0F0))
        assertEquals(GRAY, BedTeams.ofArmor(0x4C4C4C))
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

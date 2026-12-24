package xyz.skidcorp.chubws

import xyz.skidcorp.chubws.detector.PikaMessage
import xyz.skidcorp.chubws.detector.PikaMessage.*
import xyz.skidcorp.chubws.detector.PikaParser
import xyz.skidcorp.chubws.detector.TeamLine
import xyz.skidcorp.chubws.game.MatchPhase
import xyz.skidcorp.chubws.game.TeamColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PikaParserTest {
    @Test
    fun hosts() {
        for (host in listOf("play.pika-network.net", "PIKA-NETWORK.NET:25565", "play.pika-network.net.", "pika.host", "proxy001.pikasys.net")) {
            assertTrue(PikaParser.isPikaHost(host), host)
        }
        for (host in listOf("mc.hypixel.net", "notpika-network.net", "pika-network.net.example.com", "")) {
            assertFalse(PikaParser.isPikaHost(host), host)
        }
    }

    // Titles, "Map", "All Wins" and the team names are documented; the exact lines are synthetic
    @Test
    fun sidebarPhases() {
        assertEquals(MatchPhase.NONE, PikaParser.parseSidebar("§ePika§cNetwork", listOf("Rank: Titan")).phase)
        assertEquals(MatchPhase.LOBBY, PikaParser.parseSidebar("§bBed §fWars", listOf("All Wins: 12")).phase)
        assertNull(PikaParser.parseSidebar("BedWars", emptyList()).phase)
        assertNull(PikaParser.parseSidebar("BedWars", listOf("play.pika-network.net")).phase)

        val waiting = PikaParser.parseSidebar("§bBed §FWars", listOf("§7Map: §f\uD83C\uDF82Aquarium\u200B "))
        assertEquals(MatchPhase.WAITING, waiting.phase)
        assertEquals("Aquarium", waiting.mapName)
    }

    // Synthetic: no source shows how Pika marks a bed, so every common marker has to work
    @Test
    fun sidebarTeams() {
        val game = PikaParser.parseSidebar(
            "BedWars",
            listOf("§cR §fRed: §a✔", "§9Blue: §c✘ 2", "§a❤ Green", "§eYellow: 1", "§bAqua §c✘ 0", "Mode: Solo", "Redstone: x")
        )
        assertEquals(MatchPhase.PLAYING, game.phase)
        assertEquals("Solo", game.mode)
        assertEquals(
            mapOf(
                TeamColor.RED to TeamLine(true, null),
                TeamColor.BLUE to TeamLine(false, 2),
                TeamColor.GREEN to TeamLine(true, null),
                TeamColor.YELLOW to TeamLine(null, 1),
                TeamColor.AQUA to TeamLine(false, 0)
            ),
            game.teams
        )
    }

    // Documented samples, see docs/PIKA_PROTOCOL.md
    @Test
    fun documentedChat() {
        val samples = mapOf<String, PikaMessage?>(
            "  Goodluck with your BedWars Game  " to MatchStart,
            "BedWars ▸ The game will start in 60 seconds." to null,
            "BedWars ✙ §6[MVP]§r SomePlayer has joined! (2/8)" to QueueSize(8),
            "BedWars ? CoolDude99 has quit! (3/16)" to QueueSize(16),
            "Red Team's Bed has been destroyed by AcquaPanna" to BedDestroyed(TeamColor.RED),
            "⚠ Team Gray has been eliminated from the game!" to TeamEliminated(TeamColor.GRAY),
            "Pink Team's Bed experienced nuclear decay from SomePlayer" to BedDestroyed(TeamColor.PINK),
            "Gray Team's Bed shattered like ice after the touch of SomePlayer" to BedDestroyed(TeamColor.GRAY),
            "Team Upgrade ? AcquaPanna purchased Sharpened Swords I." to UpgradePurchased("Sharpened Swords I"),
            "sav1yaoff has been killed by ancientfreedom12 FINAL KILL" to PlayerDied("sav1yaoff"),
            "ejevuzmsv's deal with ureyes has run out FINAL KILL" to PlayerDied("ejevuzmsv"),
            "somikasomi2 got attacked by a carrot from Gerberas FINAL KILL [x2]" to PlayerDied("somikasomi2"),
            "BLUE AcquaPanna: no lol?" to null,
            "+ 1 Golden Ingot" to null
        )
        for ((line, expected) in samples) assertEquals(expected, PikaParser.parseChat(line), line)
    }

    @Test
    fun syntheticChat() {
        assertEquals(BedDestroyed(null), PikaParser.parseChat("Your Bed has been destroyed by Someone"))
        assertEquals(TrapTriggered("Escape Room"), PikaParser.parseChat("Your Escape Room trap has been triggered!"))
        assertEquals(MatchEnd, PikaParser.parseChat("Red Team won the game!"))
        assertEquals(PlayerDied("Alex"), PikaParser.parseChat("Alex slipped into the void for Steve"))

        // Players must not be able to fake server messages
        assertNull(PikaParser.parseChat("RED Alex: Red Team's Bed has been destroyed by me"))
        assertNull(PikaParser.parseChat("RED Alex: we won the game"))
        assertNull(PikaParser.parseChat("Alex » Steve was killed FINAL KILL"))
    }

    @Test
    fun modes() {
        assertEquals("Solo", PikaParser.modeOf(8, 8))
        assertEquals("Doubles", PikaParser.modeOf(16, 8))
        assertEquals("Triples", PikaParser.modeOf(12, 4))
        assertEquals("Quadruples", PikaParser.modeOf(16, 4))
        assertEquals("1v1", PikaParser.modeOf(2, 2))
        assertNull(PikaParser.modeOf(null, 8))
        assertNull(PikaParser.modeOf(8, 0))
        assertNull(PikaParser.modeOf(8, 3))
    }

    // Synthetic names
    @Test
    fun playerTeams() {
        assertEquals(TeamColor.GRAY, PikaParser.teamOf("Gray", "§7Alex", "Alex"))
        assertEquals(TeamColor.BLUE, PikaParser.teamOf(null, "§f[5] §9Alex", "Alex"))
        assertEquals(TeamColor.BLUE, PikaParser.teamOf("x12", "§9§lBLUE §9Alex§c", "Alex"))
        assertNull(PikaParser.teamOf("spectators", "§7Alex", "Alex"))
        assertNull(PikaParser.teamOf(null, "Alex", "Alex"))
    }
}

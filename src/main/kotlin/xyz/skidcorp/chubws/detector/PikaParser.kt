package xyz.skidcorp.chubws.detector

import xyz.skidcorp.chubws.game.MatchPhase
import xyz.skidcorp.chubws.game.TeamColor
import xyz.skidcorp.chubws.utils.removeFormatting

/** One team line of the sidebar. Null means the line doesn't say. */
data class TeamLine(val bedAlive: Boolean?, val playersLeft: Int?)

/** [phase] is null when the sidebar is loading or isn't one we know. */
data class SidebarInfo(
    val phase: MatchPhase?,
    val mapName: String? = null,
    val mode: String? = null,
    val teams: Map<TeamColor, TeamLine> = emptyMap()
)

sealed interface PikaMessage {
    data object MatchStart : PikaMessage
    data object MatchEnd : PikaMessage
    data class QueueSize(val maxPlayers: Int) : PikaMessage

    /** [team] is null when the message only says "your bed". */
    data class BedDestroyed(val team: TeamColor?) : PikaMessage
    data class TeamEliminated(val team: TeamColor) : PikaMessage
    data class PlayerDied(val name: String) : PikaMessage
    data class UpgradePurchased(val item: String) : PikaMessage
    data class TrapTriggered(val trap: String) : PikaMessage
}

/** Text in, data out. docs/PIKA_PROTOCOL.md lists the source and the certainty of every format. */
object PikaParser {
    private val HOSTS = listOf("pika-network.net", "pika.host", "pikasys.net")

    // Astral emoji, zero-width characters and variation selectors, used to keep sidebar lines unique
    private val FILLER = Regex("[\\x{1F000}-\\x{1FFFF}\\x{E0000}-\\x{E0FFF}\\u200B-\\u200F\\u2060\\uFE00-\\uFE0F\\uFEFF]")
    private val WHITESPACE = Regex("[\\s\\u00A0]+")

    private val ALL_WINS = Regex("\\ball wins\\b", RegexOption.IGNORE_CASE)
    private val MAP = Regex("^\\W*Map\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val MODE = Regex("^\\W*Mode\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val TEAM = Regex("^(?:\\W*|\\W*\\w\\W+)(${TeamColor.entries.joinToString("|") { it.name }})\\b", RegexOption.IGNORE_CASE)
    private val BED_ALIVE = Regex("[✔✓☑✅❤♥]")
    private val BED_GONE = Regex("[✘✗✖✕❌]")
    private val NUMBER = Regex("\\d+")

    private const val NAME = "\\w{1,16}"
    private val MATCH_START = Regex("^\\W*good ?luck with your BedWars game\\W*$", RegexOption.IGNORE_CASE)
    private val MATCH_END = Regex("\\bwon the game\\b|\\bgame has ended\\b", RegexOption.IGNORE_CASE)
    private val QUEUE = Regex("^BedWars \\W* ?.*\\bhas (?:joined|quit)! ?\\(\\d+/(\\d+)\\)$", RegexOption.IGNORE_CASE)
    // The rest of the line depends on the breaker's cosmetics, e.g. "Pink Team's Bed experienced nuclear decay from ..."
    private val BED_DESTROYED = Regex("^\\W*(?:(\\w+) Team['’]s Bed \\w|(Your) Bed has been destroyed\\b)", RegexOption.IGNORE_CASE)
    private val ELIMINATED = Regex("^\\W*Team (\\w+) has been eliminated\\b", RegexOption.IGNORE_CASE)
    private val PURCHASE = Regex("^Team Upgrade\\W+$NAME purchased (.+?)[.!]*$", RegexOption.IGNORE_CASE)
    private val TRAP = Regex("^(?:Team Upgrade\\W+)?(?:Your )?(.+?)(?: trap)? (?:has been|was) (?:triggered|set off|activated)\\b", RegexOption.IGNORE_CASE)
    private val PLAYER_CHAT = Regex("^[^:»]*$NAME\\s*[:»]\\s")
    private val FINAL_KILL = Regex("^($NAME)\\b.*\\bFINAL KILL(?: \\[x\\d+])?$")
    private val KILL = Regex("^($NAME) (?:(?:has been|was|got) (?:killed|slain|shot|blown|irradiated|killaura'd|attacked)|slipped into the void|fell|died|drowned|met the hacker)\\b")

    fun isPikaHost(address: String): Boolean {
        val host = address.trim().substringBefore(':').trimEnd('.').lowercase()
        return HOSTS.any { host == it || host.endsWith(".$it") }
    }

    fun clean(text: String): String =
        text.removeFormatting().replace(FILLER, "").replace(WHITESPACE, " ").trim()

    fun parseSidebar(title: String, rawLines: List<String>): SidebarInfo {
        if (rawLines.isEmpty()) return SidebarInfo(null)
        if (!clean(title).replace(" ", "").contains("bedwars", ignoreCase = true)) return SidebarInfo(MatchPhase.NONE)

        val lines = rawLines.map(::clean)
        val teams = LinkedHashMap<TeamColor, TeamLine>()
        for (line in lines) {
            val match = TEAM.find(line) ?: continue
            val team = TeamColor.byName(match.groupValues[1]) ?: continue
            teams[team] = TeamLine(
                bedAlive = if (BED_GONE.containsMatchIn(line)) false else if (BED_ALIVE.containsMatchIn(line)) true else null,
                playersLeft = NUMBER.find(line, match.range.last + 1)?.value?.toIntOrNull()
            )
        }

        val map = lines.firstNotNullOfOrNull { MAP.find(it) }?.groupValues?.get(1)
        val phase = when {
            teams.size >= 2 -> MatchPhase.PLAYING
            lines.any(ALL_WINS::containsMatchIn) -> MatchPhase.LOBBY
            map != null -> MatchPhase.WAITING
            else -> null
        }
        return SidebarInfo(phase, map, lines.firstNotNullOfOrNull { MODE.find(it) }?.groupValues?.get(1), teams)
    }

    /** Players per team, from the queue size and the number of teams, e.g. 16 players in 8 teams is Doubles. */
    fun modeOf(maxPlayers: Int?, teamCount: Int): String? {
        if (maxPlayers == null || teamCount < 2 || maxPlayers % teamCount != 0) return null
        val size = maxPlayers / teamCount
        if (teamCount == 2) return "${size}v$size"
        return when (size) {
            0 -> null
            1 -> "Solo"
            2 -> "Doubles"
            3 -> "Triples"
            4 -> "Quadruples"
            else -> "Teams of $size"
        }
    }

    /**
     * [teamId] is the scoreboard team's registered name, which contains the color on Pika.
     * [formattedName] is the tab list name; its color right before the player's name is the fallback.
     */
    fun teamOf(teamId: String?, formattedName: String, playerName: String): TeamColor? {
        if (teamId != null) {
            TeamColor.entries.firstOrNull { teamId.contains(it.name, ignoreCase = true) }?.let { return it }
        }
        val nameIndex = formattedName.lastIndexOf(playerName)
        val prefix = if (nameIndex >= 0) formattedName.substring(0, nameIndex) else formattedName
        val code = Regex("§([0-9a-f])", RegexOption.IGNORE_CASE).findAll(prefix).lastOrNull()?.groupValues?.get(1)?.lowercase()?.single()
        // Light gray is also what spectators and players without a team get, so it never counts
        return TeamColor.entries.firstOrNull { it.code == code }
    }

    fun parseChat(raw: String): PikaMessage? {
        val message = clean(raw)

        // Anchored formats a player's chat line can't imitate, because it starts with their team or rank
        if (MATCH_START.matches(message)) return PikaMessage.MatchStart
        QUEUE.find(message)?.let { return PikaMessage.QueueSize(it.groupValues[1].toInt()) }
        PURCHASE.find(message)?.let { return PikaMessage.UpgradePurchased(it.groupValues[1]) }
        BED_DESTROYED.find(message)?.let {
            val owner = it.groupValues[1].ifEmpty { it.groupValues[2] }
            val team = TeamColor.byName(owner)
            if (team != null || owner.equals("Your", ignoreCase = true)) return PikaMessage.BedDestroyed(team)
        }

        ELIMINATED.find(message)?.let { match ->
            TeamColor.byName(match.groupValues[1])?.let { return PikaMessage.TeamEliminated(it) }
        }

        if (PLAYER_CHAT.containsMatchIn(message)) return null
        if (MATCH_END.containsMatchIn(message)) return PikaMessage.MatchEnd
        TRAP.find(message)?.let { return PikaMessage.TrapTriggered(it.groupValues[1]) }
        (FINAL_KILL.find(message) ?: KILL.find(message))?.let { return PikaMessage.PlayerDied(it.groupValues[1]) }
        return null
    }
}

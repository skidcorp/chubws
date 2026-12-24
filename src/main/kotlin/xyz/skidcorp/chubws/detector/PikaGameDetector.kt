package xyz.skidcorp.chubws.detector

import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.WorldClient
import net.minecraft.client.network.NetworkPlayerInfo
import net.minecraft.scoreboard.ScorePlayerTeam
import net.minecraft.util.IChatComponent
import net.minecraft.world.WorldSettings
import xyz.skidcorp.chubws.event.ClientReceiveMessageEvents
import xyz.skidcorp.chubws.event.ClientTickEvents
import xyz.skidcorp.chubws.game.MatchPhase
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.game.TeamColor
import xyz.skidcorp.chubws.game.TeamStatus
import xyz.skidcorp.chubws.utils.Debug

/** The only reader of the server address, sidebar, tab list teams and chat. Writes [PikaGameState]. */
object PikaGameDetector {
    private const val POLL_INTERVAL_TICKS = 5

    private val listeners = ArrayList<(PikaMessage) -> Unit>()

    private var world: WorldClient? = null
    private var ticks = 0

    private var queueSize: Int? = null
    private var sidebarMode: String? = null
    private val destroyedBeds = HashSet<TeamColor>()
    private val eliminated = HashSet<TeamColor>()

    /** Beds are only known to be alive if we were here when the match started. */
    private var sawStart = false

    fun register() {
        ClientTickEvents.START_CLIENT_TICK.register(::onTick)
        ClientReceiveMessageEvents.GAME.register(::onChat)
    }

    /** Called for every recognised chat message, after the state was updated. */
    fun onMessage(listener: (PikaMessage) -> Unit) {
        listeners.add(listener)
    }

    private fun onTick(mc: Minecraft) {
        val current = mc.theWorld
        if (current !== world) {
            world = current
            onWorldChange(mc)
        }
        if (current == null || mc.thePlayer == null || !PikaGameState.onPika) return

        ticks = (ticks + 1) % POLL_INTERVAL_TICKS
        if (ticks == 0) poll(mc, current)
    }

    /** The proxy gives us a new world on every server switch, and none after a disconnect. */
    private fun onWorldChange(mc: Minecraft) {
        PikaGameState.phase = MatchPhase.NONE
        PikaGameState.teams = emptyMap()
        PikaGameState.ownTeam = null
        destroyedBeds.clear()
        eliminated.clear()
        sawStart = false

        val address = if (world == null || mc.isSingleplayer) null else mc.currentServerData?.serverIP
        PikaGameState.onPika = address != null && PikaParser.isPikaHost(address)
        if (address == null) forgetQueue()
    }

    private fun forgetQueue() {
        PikaGameState.mapName = null
        PikaGameState.mode = null
        sidebarMode = null
        queueSize = null
    }

    private fun poll(mc: Minecraft, world: WorldClient) {
        val scoreboard = world.scoreboard
        val ownColor = scoreboard.getPlayersTeam(mc.thePlayer.name)?.chatFormat?.colorIndex ?: -1
        val objective = (if (ownColor >= 0) scoreboard.getObjectiveInDisplaySlot(3 + ownColor) else null)
            ?: scoreboard.getObjectiveInDisplaySlot(1)
            ?: return

        val lines = scoreboard.getSortedScores(objective)
            .filter { it.playerName != null && !it.playerName.startsWith("#") }
            .map { ScorePlayerTeam.formatPlayerName(scoreboard.getPlayersTeam(it.playerName), it.playerName) }
        val sidebar = PikaParser.parseSidebar(objective.displayName, lines)
        val previous = PikaGameState.phase
        // The start message already told us, even if the sidebar has no team lines or is still the waiting room's
        val phase = if (previous == MatchPhase.PLAYING && (sidebar.phase == null || sidebar.phase == MatchPhase.WAITING)) previous
            else sidebar.phase ?: return

        when (phase) {
            MatchPhase.NONE, MatchPhase.LOBBY -> forgetQueue()
            MatchPhase.WAITING -> if (previous == MatchPhase.ENDED) return
            MatchPhase.PLAYING -> if (previous == MatchPhase.ENDED) return else startMatch(sawStart = previous == MatchPhase.WAITING)
            MatchPhase.ENDED -> return
        }
        if (phase == MatchPhase.WAITING && previous != phase) {
            // Queued straight into another game; the queue size is already this game's
            PikaGameState.mapName = null
            PikaGameState.mode = null
            sidebarMode = null
        }
        PikaGameState.phase = phase
        sidebar.mapName?.let { PikaGameState.mapName = it }
        sidebar.mode?.let { sidebarMode = it }
        // Teams missing from the sidebar are still in the tab list, or were there earlier
        val teams: Set<TeamColor> = if (phase != MatchPhase.PLAYING) emptySet()
            else sidebar.teams.keys + PikaGameState.teams.keys + tabTeams(mc)
        PikaGameState.mode = sidebarMode ?: PikaGameState.mode
            // Wait for a stable count, as the lines arrive one by one
            ?: if (teams.size == PikaGameState.teams.size) PikaParser.modeOf(queueSize, teams.size) else null

        if (phase != MatchPhase.PLAYING) return
        mc.netHandler?.getPlayerInfo(mc.thePlayer.uniqueID)?.let(::teamOf)?.let { PikaGameState.ownTeam = it }
        PikaGameState.teams = teams.associateWith { team ->
            val line = sidebar.teams[team]
            val alive = if (team in destroyedBeds || team in eliminated) false else line?.bedAlive ?: if (sawStart) true else null
            TeamStatus(alive, if (team in eliminated) 0 else line?.playersLeft)
        }
    }

    /** Only by scoreboard team: a name's color can also be a rank, which would add a team that isn't playing. */
    private fun tabTeams(mc: Minecraft): List<TeamColor> =
        mc.netHandler?.playerInfoMap.orEmpty().mapNotNull { PikaParser.teamOf(it.playerTeam?.registeredName, "", "") }

    private fun startMatch(sawStart: Boolean) {
        if (PikaGameState.phase == MatchPhase.PLAYING) return
        this.sawStart = sawStart
        destroyedBeds.clear()
        eliminated.clear()
        PikaGameState.teams = emptyMap()
        PikaGameState.ownTeam = null
        PikaGameState.phase = MatchPhase.PLAYING
        PikaGameState.matchId++
        Debug.log("Match ${PikaGameState.matchId} started on ${PikaGameState.mapName}")
    }

    private fun onChat(component: IChatComponent, fromActionBar: Boolean) {
        if (fromActionBar || !PikaGameState.onPika) return
        val message = PikaParser.parseChat(component.unformattedText) ?: return
        when (message) {
            is PikaMessage.QueueSize -> queueSize = message.maxPlayers
            is PikaMessage.MatchStart -> startMatch(sawStart = true)
            is PikaMessage.MatchEnd -> if (PikaGameState.phase == MatchPhase.PLAYING) PikaGameState.phase = MatchPhase.ENDED
            is PikaMessage.BedDestroyed -> (message.team ?: PikaGameState.ownTeam)?.let { team ->
                destroyedBeds.add(team)
                PikaGameState.teams += team to TeamStatus(false, PikaGameState.teams[team]?.playersLeft)
            }
            is PikaMessage.TeamEliminated -> {
                eliminated.add(message.team)
                PikaGameState.teams += message.team to TeamStatus(false, 0)
            }
            else -> {}
        }
        Debug.log("$message")
        for (listener in listeners) listener(message)
    }

    /** The team of a player in the tab list, or null for spectators and players without one. */
    fun teamOf(info: NetworkPlayerInfo): TeamColor? {
        if (info.gameType == WorldSettings.GameType.SPECTATOR) return null
        return PikaParser.teamOf(
            info.playerTeam?.registeredName,
            Minecraft.getMinecraft().ingameGUI.tabList.getPlayerName(info),
            info.gameProfile.name
        )
    }
}

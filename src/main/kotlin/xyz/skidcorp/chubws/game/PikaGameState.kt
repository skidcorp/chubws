package xyz.skidcorp.chubws.game

import xyz.skidcorp.chubws.config.ChubwsConfig

enum class MatchPhase { NONE, LOBBY, WAITING, PLAYING, ENDED }

/** What the scoreboard and chat say about one team. Null when the server didn't tell us. */
data class TeamStatus(val bedAlive: Boolean?, val playersLeft: Int? = null) {
    val eliminated: Boolean get() = bedAlive == false && playersLeft == 0
}

/**
 * Single source of truth for the features. Only PikaGameDetector writes it; everything else reads.
 * Unknown values are null or empty, never guessed.
 */
object PikaGameState {
    var onPika = false
        get() = ChubwsConfig.enabled && field
        internal set

    var phase = MatchPhase.NONE
        get() = if (onPika) field else MatchPhase.NONE
        internal set

    /** Bumped for every new match, so features know when to drop what they remembered. */
    var matchId = 0
        internal set

    /** Mode and map as the server names them; without a mode line, the mode is worked out from the team size. */
    var mode: String? = null
        internal set
    var mapName: String? = null
        internal set

    var ownTeam: TeamColor? = null
        internal set

    @Volatile
    var teams: Map<TeamColor, TeamStatus> = emptyMap()
        internal set

    /** On a BedWars server, lobby included. */
    val inBedwars: Boolean get() = phase != MatchPhase.NONE
    val inLobby: Boolean get() = phase == MatchPhase.LOBBY
    val inGame: Boolean get() = phase == MatchPhase.PLAYING

    val ownBedDestroyed: Boolean
        get() = inGame && ownTeam?.let { teams[it]?.bedAlive } == false
}

package xyz.skidcorp.chubws.features.teammates

import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.detector.PikaGameDetector
import xyz.skidcorp.chubws.detector.PikaMessage
import xyz.skidcorp.chubws.event.ClientTickEvents
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.utils.NotifySounds
import xyz.skidcorp.chubws.utils.removeFormatting

/** Reports a death from the kill feed or from the player's state, whichever we see first. */
object TeammateDeathNotifier {
    private const val CHECK_INTERVAL_TICKS = 2

    /** The kill feed and the state change describe the same death when they are this close together. */
    private const val SAME_DEATH_MS = 3000L

    private val seenAlive = HashSet<String>()
    private val lastDeath = HashMap<String, Long>()
    private var matchId: Int? = null
    private var ticks = 0

    fun register() {
        ClientTickEvents.START_CLIENT_TICK.register { onTick() }
        PikaGameDetector.onMessage { message ->
            if (message is PikaMessage.PlayerDied && message.name in seenAlive) onDeath(message.name)
        }
    }

    private fun onTick() {
        if (!ChubwsConfig.teammateDeathSound || !PikaGameState.inGame || matchId != PikaGameState.matchId) {
            matchId = PikaGameState.matchId
            seenAlive.clear()
            lastDeath.clear()
            return
        }

        ticks = (ticks + 1) % CHECK_INTERVAL_TICKS
        if (ticks != 0) return

        val (dead, alive) = Teammates.collect(includeSelf = false, includeDead = true, range = 0f, max = Int.MAX_VALUE)
            .partition { it.dead }
        for (teammate in dead) {
            val name = teammate.displayName.removeFormatting()
            if (name in seenAlive) onDeath(name)
        }
        seenAlive.clear()
        alive.mapTo(seenAlive) { it.displayName.removeFormatting() }
    }

    private fun onDeath(name: String) {
        val now = System.currentTimeMillis()
        val previous = lastDeath.put(name, now)
        if (previous != null && now - previous < SAME_DEATH_MS) return
        NotifySounds.play(ChubwsConfig.teammateDeathSoundType, survivalOnly = false)
    }
}

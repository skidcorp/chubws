package xyz.skidcorp.chubws.features.upgrades

import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.detector.PikaGameDetector
import xyz.skidcorp.chubws.detector.PikaMessage
import xyz.skidcorp.chubws.event.ClientTickEvents
import xyz.skidcorp.chubws.game.PikaGameState

class UpgradesLine(val kind: Kind, val text: String = "", val level: String? = null) {
    enum class Kind { HEADING, ENTRY, BLANK }
}

class BedwarsUpgradesService {
    /** Name without the level, as the server spells it, to the highest level bought. */
    private val upgrades = LinkedHashMap<String, Int>()
    private val activeTraps = ArrayList<String>()

    companion object {
        /** Upgrades listed in PikaNetwork's BedWars guide, in the default order. Others are shown after them. */
        val UPGRADES = listOf(
            "Sharpened Swords",
            "Reinforced Armor",
            "Maniac Miner",
            "Forge",
            "Heal Pool"
        )

        private const val BLINDNESS_TRAP = "Escape Room"
        private const val FATIGUE_TRAP = "Show Me Your Hands"
        private val LEVEL = Regex("^(.+?) (I{1,3}|IV|V|\\d+)$")
        private val ROMAN = listOf("I", "II", "III", "IV", "V")

        fun example(): BedwarsUpgradesService = BedwarsUpgradesService().also {
            it.purchase("Sharpened Swords I")
            it.purchase("Reinforced Armor III")
            it.purchase("Heal Pool")
            it.purchase(FATIGUE_TRAP)
            it.purchase(BLINDNESS_TRAP)
        }

        private fun isTrap(name: String): Boolean =
            name.equals(BLINDNESS_TRAP, ignoreCase = true) || name.equals(FATIGUE_TRAP, ignoreCase = true)
                    || name.contains("trap", ignoreCase = true) || name.contains("alarm", ignoreCase = true)

        private fun withoutTrapSuffix(name: String): String =
            if (name.endsWith(" trap", ignoreCase = true)) name.dropLast(5) else name
    }

    @Synchronized
    fun reset() {
        upgrades.clear()
        activeTraps.clear()
    }

    @Synchronized
    fun purchase(item: String) {
        if (isTrap(item)) {
            activeTraps.add(item)
            return
        }
        val match = LEVEL.find(item)
        val name = match?.groupValues?.get(1) ?: item
        val level = match?.groupValues?.get(2)?.let { it.toIntOrNull() ?: (ROMAN.indexOf(it) + 1) } ?: 1
        upgrades[name] = maxOf(upgrades[name] ?: 0, level)
    }

    @Synchronized
    fun trapTriggered(trap: String) {
        val index = activeTraps.indexOfFirst { withoutTrapSuffix(it).equals(withoutTrapSuffix(trap), ignoreCase = true) }
        if (index >= 0) activeTraps.removeAt(index)
    }

    @Synchronized
    fun getDisplayLines(
        shortNames: Boolean,
        romanNumerals: Boolean,
        upgradeOrder: List<String> = UPGRADES,
        showCounts: Boolean = false,
        hideWhenNone: Boolean = false
    ): List<UpgradesLine> {
        val lines = ArrayList<UpgradesLine>()

        fun level(value: Int): String = if (romanNumerals) romanNumeral(value) else value.toString()

        val upgrades = upgrades.map { (name, level) ->
            name to UpgradesLine(UpgradesLine.Kind.ENTRY, shortName(name, shortNames), if (level > 1) level(level) else null)
        }.toMutableList()

        // Slots missing from the user's order (e.g. added in a later version) keep their default order at the end.
        fun orderOf(slot: String): Int {
            val index = upgradeOrder.indexOf(slot)
            val default = UPGRADES.indexOf(slot)
            return if (index >= 0) index else upgradeOrder.size + if (default >= 0) default else UPGRADES.size
        }
        upgrades.sortBy { orderOf(it.first) }

        val showUpgrades = upgrades.isNotEmpty() || !hideWhenNone
        val showTraps = activeTraps.isNotEmpty() || !hideWhenNone

        if (showUpgrades) {
            lines.add(heading("Upgrades:", upgrades.size, showCounts))
            upgrades.mapTo(lines) { it.second }

            if (upgrades.isEmpty()) {
                lines.add(UpgradesLine(UpgradesLine.Kind.ENTRY, "None"))
            }
        }

        if (showUpgrades && showTraps) {
            lines.add(UpgradesLine(UpgradesLine.Kind.BLANK))
        }

        if (showTraps) {
            lines.add(heading("Traps:", activeTraps.size, showCounts))

            if (activeTraps.isEmpty()) {
                lines.add(UpgradesLine(UpgradesLine.Kind.ENTRY, "None"))
            } else {
                for (trap in activeTraps) {
                    lines.add(UpgradesLine(UpgradesLine.Kind.ENTRY, if (shortNames) shortTrapName(trap) else trap))
                }
            }
        }

        return lines
    }

    private fun heading(text: String, count: Int, showCount: Boolean): UpgradesLine =
        UpgradesLine(UpgradesLine.Kind.HEADING, text, if (showCount && count > 0) "($count)" else null)

    private fun shortName(fullName: String, short: Boolean): String {
        if (!short) return fullName
        return when (fullName) {
            "Sharpened Swords" -> "Sharp"
            "Reinforced Armor" -> "Prot"
            "Maniac Miner" -> "Haste"
            else -> fullName
        }
    }

    private fun shortTrapName(fullName: String): String =
        when {
            fullName.equals(FATIGUE_TRAP, ignoreCase = true) -> "Fatigue"
            fullName.equals(BLINDNESS_TRAP, ignoreCase = true) -> "Blind"
            else -> withoutTrapSuffix(fullName)
        }

    private fun romanNumeral(number: Int): String = ROMAN.getOrNull(number - 1) ?: number.toString()
}

object BedwarsUpgradesTracker {
    val service = BedwarsUpgradesService()

    private var registered = false
    private var lastMatchId: Int? = null

    fun register() {
        if (registered) return
        registered = true

        PikaGameDetector.onMessage { message ->
            if (!inSession) return@onMessage
            forgetOldMatch()
            when (message) {
                is PikaMessage.UpgradePurchased -> service.purchase(message.item)
                is PikaMessage.TrapTriggered -> service.trapTriggered(message.trap)
                else -> {}
            }
        }
        ClientTickEvents.START_CLIENT_TICK.register { if (inSession) forgetOldMatch() }
    }

    val inSession: Boolean
        get() = ChubwsConfig.debugModeEnabled || PikaGameState.inGame

    private fun forgetOldMatch() {
        if (lastMatchId == PikaGameState.matchId) return
        lastMatchId = PikaGameState.matchId
        service.reset()
    }
}

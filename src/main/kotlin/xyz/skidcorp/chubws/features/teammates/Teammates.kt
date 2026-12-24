package xyz.skidcorp.chubws.features.teammates

import net.minecraft.client.Minecraft
import net.minecraft.client.network.NetworkPlayerInfo
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.ResourceLocation
import xyz.skidcorp.chubws.detector.PikaGameDetector
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.game.TeamColor
import xyz.skidcorp.chubws.utils.removeFormatting

private typealias TabEntry = NetworkPlayerInfo
private typealias PlayerEntity = EntityPlayer
/** Texture id of a player's skin. */
typealias SkinId = ResourceLocation

/**
 * Finds your teammates and their health.
 * Teammates are the tab list players [PikaGameDetector] puts on our team.
 */
object Teammates {
    class Teammate(
        /** Name with the team's color code in front. */
        val displayName: String,
        /** Health + Absorption in half hearts, or -1 if unknown. */
        val health: Float,
        val maxHealth: Float,
        val dead: Boolean = false,
        /** Skin to draw the head from, or null for the default skin. */
        val skin: SkinId? = null
    )

    /**
     * Everyone seen alive on our team this game, with their skin. When a player dies the server may
     * turn them into a spectator or drop them from the tab list, so after that their team can't
     * be read from the tab list any more.
     */
    private val knownTeammates = LinkedHashMap<String, SkinId>()
    private var knownTeam: TeamColor? = null
    private var knownServer: Int? = null

    /**
     * Teammates sorted by name, or by distance when [range] is above 0 (then only
     * teammates loaded within that many blocks are listed). At most [max] are returned.
     */
    fun collect(includeSelf: Boolean, includeDead: Boolean, range: Float, max: Int): List<Teammate> {
        val mc =
            Minecraft.getMinecraft()

        val me = mc.thePlayer ?: return emptyList()
        val world = mc.theWorld ?: return emptyList()
        val net = mc.netHandler ?: return emptyList()
        val entries: Collection<TabEntry> = net.playerInfoMap
        val myName = me.name

        // Forget the old team when we move to another server (a new game)
        val server = PikaGameState.matchId
        if (server != knownServer) {
            knownServer = server
            knownTeammates.clear()
            knownTeam = null
        }

        // Stays known after we die ourselves, so the HUD keeps showing the team we were on
        val myTeam = PikaGameState.ownTeam ?: return emptyList()
        if (myTeam != knownTeam) {
            knownTeammates.clear()
            knownTeam = myTeam
        }

        val nearbyOnly = range > 0
        val rangeSq = range.toDouble() * range
        val distances = HashMap<Teammate, Double>()
        val result = ArrayList<Teammate>()
        val inTabList = HashSet<String>()

        for (info in entries) {
            val name = nameOf(info)
            val skin = skinOf(info)
            val team = PikaGameDetector.teamOf(info)
            val alive = team == myTeam
            if (alive) {
                knownTeammates[name] = skin
            } else if (team != null) {
                // Alive on another team, so never one of ours
                knownTeammates.remove(name)
            }
            inTabList.add(name)
            if (!includeSelf && name == myName) continue

            val displayName = "§${myTeam.code}$name"

            val player: PlayerEntity? = if (alive) world.getPlayerEntityByName(name) else null

            if (nearbyOnly) {
                // Unloaded players and spectators have no usable position, so they can't be "nearby".
                if (!alive || player == null) continue

                val distSq = player.getDistanceSqToEntity(me)
                if (distSq > rangeSq) continue

                val teammate =
                    if (isDead(player)) Teammate(displayName, 0f, player.maxHealth, true, skin)
                    else Teammate(displayName, player.health + player.absorptionAmount, player.maxHealth, skin = skin)

                if (!teammate.dead || includeDead) {
                    distances[teammate] = distSq
                    result.add(teammate)
                }
                continue
            }

            if (!alive) {
                if (includeDead && name in knownTeammates) result.add(Teammate(displayName, 0f, 20f, true, skin))
                continue
            }

            when {
                // Death animation, before the server switches them to spectator.
                player != null && isDead(player) ->
                    if (includeDead) result.add(Teammate(displayName, 0f, player.maxHealth, true, skin))

                player != null -> result.add(Teammate(displayName, player.health + player.absorptionAmount, player.maxHealth, skin = skin))

                // Out of render distance, fall back to the health in the tab list, if the server shows it.
                else -> result.add(Teammate(displayName, tabListHealth(name) ?: -1f, 20f, skin = skin))
            }
        }

        // Teammates who dropped out of the tab list after dying (they can't be "nearby")
        if (includeDead && !nearbyOnly) {
            for ((name, skin) in knownTeammates) {
                if (name in inTabList || (!includeSelf && name == myName)) continue
                result.add(Teammate("§${myTeam.code}$name", 0f, 20f, true, skin))
            }
        }

        if (nearbyOnly) {
            result.sortBy { distances[it] }
        } else {
            result.sortBy { it.displayName.removeFormatting().lowercase() }
        }

        return result.take(max.coerceAtLeast(0))
    }

    private fun nameOf(info: TabEntry): String =
        info.gameProfile.name

    private fun skinOf(info: TabEntry): SkinId =
        info.locationSkin

    private fun isDead(player: PlayerEntity): Boolean =
        player.isDead || player.health <= 0

    private fun tabListHealth(name: String): Float? {
        val scoreboard = Minecraft.getMinecraft().theWorld?.scoreboard ?: return null
        val objective = scoreboard.getObjectiveInDisplaySlot(0) ?: return null
        // getObjectivesForEntity doesn't create an empty score like getValueFromObjective would.
        return scoreboard.getObjectivesForEntity(name)[objective]?.scorePoints?.toFloat()
    }
}

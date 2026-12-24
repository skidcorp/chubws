package xyz.skidcorp.chubws.features.hud

import net.minecraft.client.Minecraft
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.game.PikaGameState
import kotlin.math.floor

/** Game info shown by the text HUDs. */
object BedwarsInfo {
    /** True when the HUDs should draw outside the HUD editor. */
    val active: Boolean
        get() = ChubwsConfig.debugModeEnabled || PikaGameState.inBedwars

    /** First Y level where blocks can no longer be placed, or null if unknown. */
    fun maxBuildY(): Int? {
        // Debug height is the darkened layer, which is the last placeable one
        if (ChubwsConfig.debugModeEnabled) return ChubwsConfig.debugModeHeight + 1

        return ChubwsConfig.heightLimitY.takeIf { it > 0 }
    }

    /** How many more blocks the player can stack under themselves before hitting the limit. */
    fun blocksUntilHeightLimit(): Int? {
        val maxBuild = maxBuildY() ?: return null

        val mc =
            Minecraft.getMinecraft()

        val feetY =
            floor(mc.thePlayer?.posY ?: return null).toInt()

        return (maxBuild - feetY).coerceAtLeast(0)
    }

    fun mapName(): String? = PikaGameState.mapName?.takeIf { it.isNotBlank() }

    fun modeName(): String? = PikaGameState.mode?.takeIf { it.isNotBlank() }
}

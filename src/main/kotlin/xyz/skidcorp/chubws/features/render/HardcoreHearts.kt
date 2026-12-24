package xyz.skidcorp.chubws.features.render

import net.minecraft.client.Minecraft
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.game.PikaGameState

object HardcoreHearts {
    fun shouldForce(): Boolean {
        if (!ChubwsConfig.hardcoreHearts || !PikaGameState.ownBedDestroyed) return false

        // A hardcore death screen has no respawn button, so never force it while dead
        val player = Minecraft.getMinecraft().thePlayer
        return player != null && player.health > 0
    }
}

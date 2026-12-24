package xyz.skidcorp.chubws.features.notifications

import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import net.minecraft.client.entity.EntityPlayerSP as LocalPlayer
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.utils.Constants

object MiningFatigueNotifier {
    fun onEffectAdded(entity: Any, miningFatigue: Boolean) {
        if (ChubwsConfig.notifyMiningFatigue && miningFatigue && PikaGameState.inGame && entity is LocalPlayer) {
            Notifications.send(Constants.MOD_NAME, "You have mining fatigue!")
        }
    }
}

package xyz.skidcorp.chubws.features.render

import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.game.PikaGameState

import net.minecraft.item.ItemArmor
import net.minecraft.item.ItemStack

object HideArmor {
    @JvmStatic
    fun shouldHideArmor(stack: ItemStack?): Boolean {
        if (!ChubwsConfig.hideArmor)
            return false

        val item = stack?.item
        
        if (item !is ItemArmor)
            return false
        
        // Outside a game leather armor may be a cosmetic, so only hide it while playing
        return item.armorMaterial == ItemArmor.ArmorMaterial.LEATHER
                && (ChubwsConfig.debugModeEnabled || PikaGameState.inGame)
    }
}

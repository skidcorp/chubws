package xyz.skidcorp.chubws.utils

import net.minecraft.client.Minecraft

object NotifySounds {
    fun play(index: Int, survivalOnly: Boolean) {
        val mc = Minecraft.getMinecraft()
        val player = mc.thePlayer ?: return
        if (survivalOnly && !mc.playerController.gameIsSurvivalOrAdventure()) return
        val sound = when (index) {
            0 -> "random.orb"
            1 -> "mob.irongolem.hit"
            2 -> "mob.blaze.hit"
            3 -> "random.anvil_land"
            4 -> "mob.horse.death"
            5 -> "mob.ghast.scream"
            6 -> "mob.guardian.land.hit"
            7 -> "mob.cat.meow"
            8 -> "mob.wolf.bark"
            else -> return
        }
        player.playSound(sound, 1f, 1f)
    }
}

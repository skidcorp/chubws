package xyz.skidcorp.chubws.features.resources

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.inventory.GuiChest
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.inventory.ContainerChest
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.MovingObjectPosition
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.features.shop.BedwarsShop
import xyz.skidcorp.chubws.game.PikaGameState

/** Counts resources. The server never sends the ender chest unless it's open, so its counts are from the last time it was. */
object ItemTracker {
    // Lazy: the item registry is not filled yet when the mod initializes
    private val RESOURCES: List<Item> by lazy { listOf(Items.iron_ingot, Items.gold_ingot, Items.diamond, Items.emerald) }

    private var lastMatchId: Int? = null
    private var enderChestTargeted = false

    var inventory = HashMap<Item, Int>()
    var enderChest = HashMap<Item, Int>()

    fun register() {
        MinecraftClientEvents.TICK_END.register {
            forgetOldMatch()
            scan()
        }
    }

    private fun forgetOldMatch() {
        val inBedwars = ChubwsConfig.debugModeEnabled || PikaGameState.inBedwars
        if (inBedwars && lastMatchId == PikaGameState.matchId) return

        lastMatchId = PikaGameState.matchId
        inventory = count(emptyList())
        enderChest = count(emptyList())
    }

    private fun scan() {
        val mc = Minecraft.getMinecraft()
        val player = mc.thePlayer ?: return

        inventory = count(player.inventory.mainInventory.asList())

        if (mc.currentScreen == null) trackTarget(mc)

        val container = player.openContainer
        if (mc.currentScreen !is GuiChest || container !is ContainerChest || !enderChestTargeted) return
        val chest = container.lowerChestInventory
        if (BedwarsShop.isShopTitle(chest.displayName.unformattedText)) return

        enderChest = count((0 until chest.sizeInventory).map(chest::getStackInSlot))
    }

    private fun count(stacks: List<ItemStack?>): HashMap<Item, Int> =
        RESOURCES.associateWithTo(HashMap()) { item -> stacks.sumOf { if (it?.item == item) it.stackSize else 0 } }

    /** Remembers whether the chest or NPC we last looked at was an ender chest, as the window opens a moment later. */
    private fun trackTarget(mc: Minecraft) {
        val target = mc.objectMouseOver ?: return
        when (target.typeOfHit) {
            MovingObjectPosition.MovingObjectType.ENTITY -> enderChestTargeted = false
            MovingObjectPosition.MovingObjectType.BLOCK -> when (mc.theWorld?.getBlockState(target.blockPos)?.block) {
                Blocks.ender_chest -> enderChestTargeted = true
                Blocks.chest, Blocks.trapped_chest -> enderChestTargeted = false
            }
            else -> {}
        }
    }
}

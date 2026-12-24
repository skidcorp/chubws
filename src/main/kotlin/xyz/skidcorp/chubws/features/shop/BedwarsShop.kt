package xyz.skidcorp.chubws.features.shop

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.inventory.GuiChest
import net.minecraft.client.gui.inventory.GuiContainer
import net.minecraft.inventory.ContainerChest
import net.minecraft.inventory.Slot
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.utils.removeFormatting

object BedwarsShop {
    private val PRICE = Regex("\\b(?:cost|price)\\b|\\b\\d+ (?:iron|gold|diamond|emerald)s?\\b", RegexOption.IGNORE_CASE)

    fun isShopTitle(title: String): Boolean = title.removeFormatting().contains("shop", ignoreCase = true)

    /** Shop entries state a price; items stored in a chest don't. */
    fun hasPrice(lore: List<String>): Boolean = lore.any { PRICE.containsMatchIn(it.removeFormatting()) }

    /** A second action on the same item means a middle click could do the wrong one. */
    fun hasLeftClickAction(lore: List<String>): Boolean =
        lore.any { line -> line.removeFormatting().replace('-', ' ').contains("left click", ignoreCase = true) }

    /** True when clicks on this slot should be sent as middle clicks. */
    @JvmStatic
    fun usesMiddleClick(gui: GuiContainer, slot: Slot?): Boolean {
        if (!ChubwsConfig.middleClickInBedwarsShop || !PikaGameState.inGame) return false
        val container = gui.inventorySlots
        if (gui !is GuiChest || container !is ContainerChest) return false
        if (slot == null || !slot.hasStack || slot.inventory !== container.lowerChestInventory) return false

        val lore = slot.stack.getTooltip(Minecraft.getMinecraft().thePlayer, false).drop(1)
        if (hasLeftClickAction(lore)) return false
        return isShopTitle(container.lowerChestInventory.displayName.unformattedText) || hasPrice(lore)
    }
}

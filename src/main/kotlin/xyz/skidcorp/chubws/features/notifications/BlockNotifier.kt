package xyz.skidcorp.chubws.features.notifications

import net.minecraft.block.BlockTNT as TntBlock
import net.minecraft.client.Minecraft
import net.minecraft.item.ItemBlock as BlockItem
import net.minecraft.item.ItemStack
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.event.ClientTickEvents
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.utils.Constants
import xyz.skidcorp.chubws.utils.NotifySounds

/** Turns block counts into alerts, one per occurrence. */
class BlockAlerts {
    enum class Alert { LOW, OUT }

    private var warned = false
    private var previousHeld = 0

    /** [held] is the size of the held block stack (0 without one), [total] every block in the inventory. */
    fun update(held: Int, total: Int, threshold: Int): Alert? {
        // Only the last block being placed counts: dying empties a whole inventory at once
        val ranOut = previousHeld == 1 && total == 0
        previousHeld = held

        if (ranOut) {
            warned = false
            return Alert.OUT
        }
        if (held == 0) return null
        if (held > threshold) warned = false
        else if (!warned) {
            warned = true
            return Alert.LOW
        }
        return null
    }

    fun reset() {
        warned = false
        previousHeld = 0
    }
}

object BlockNotifier {
    private val alerts = BlockAlerts()

    fun register() {
        ClientTickEvents.START_CLIENT_TICK.register { onTick() }
    }

    private fun onTick() {
        val player = Minecraft.getMinecraft().thePlayer
        if (!ChubwsConfig.blockNotify || !PikaGameState.inGame || player == null || player.health <= 0) {
            alerts.reset()
            return
        }

        val total = player.inventory.mainInventory.sumOf(::blockCount)
        val alert = alerts.update(blockCount(player.currentEquippedItem), total, ChubwsConfig.blockNumber) ?: return
        NotifySounds.play(ChubwsConfig.blockNotifySound, survivalOnly = true)
        if (alert == BlockAlerts.Alert.OUT) Notifications.send(Constants.MOD_NAME, "You are out of blocks!")
    }

    private fun blockCount(stack: ItemStack?): Int {
        val item = stack?.item
        return if (item is BlockItem && item.block !is TntBlock) stack.stackSize else 0
    }
}

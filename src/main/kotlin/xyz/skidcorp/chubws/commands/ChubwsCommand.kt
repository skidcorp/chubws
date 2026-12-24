package xyz.skidcorp.chubws.commands

import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents
import org.polyfrost.oneconfig.api.commands.v1.CommandManager.literal
import org.polyfrost.oneconfig.utils.v1.dsl.openUI
import org.polyfrost.oneconfig.internal.legacy.command.ClientCommandRegistrationCallback
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.utils.Constants

object ChubwsCommand {
    private var shouldOpenConfig: Boolean = false

    fun register() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(
                literal(Constants.MOD_ID)
                    .executes { _ ->
                        shouldOpenConfig = true
                        return@executes 1
                    }
            )
        }

        MinecraftClientEvents.TICK_END.register {
            if (!shouldOpenConfig) return@register

            ChubwsConfig.openUI()

            shouldOpenConfig = false
        }
    }
}

package xyz.skidcorp.chubws

import net.ornithemc.osl.entrypoints.api.ModInitializer
import xyz.skidcorp.chubws.commands.*
import xyz.skidcorp.chubws.config.*
import xyz.skidcorp.chubws.detector.PikaGameDetector
import xyz.skidcorp.chubws.features.hud.*
import xyz.skidcorp.chubws.features.notifications.*
import xyz.skidcorp.chubws.features.render.*
import xyz.skidcorp.chubws.features.resources.*
import xyz.skidcorp.chubws.features.teammates.*
import xyz.skidcorp.chubws.features.upgrades.*
import xyz.skidcorp.chubws.utils.*

class Chubws : ModInitializer {
    override fun init() {
        ChubwsCommand.register()

        ChubwsConfig.register()

        HeightLimitRenderer.register()

        BedwarsResourceDisplay.register()
        UpgradesHUD.register()
        HeightLimitHud.register()
        MapNameHud.register()
        GameModeHud.register()
        TeammateHud.register()
        BedStatusHud.register()

        PikaGameDetector.register()

        ColoredBeds.register()
        BedLabels.register()

        ItemTracker.register()

        BlockNotifier.register()

        TeammateDeathNotifier.register()

        Debug.forceLog("${Constants.MOD_VERSION} Initialized!")
    }
}

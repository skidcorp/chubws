package xyz.skidcorp.chubws.features.hud

import org.polyfrost.oneconfig.api.hud.v1.HudManager
import xyz.skidcorp.chubws.utils.Constants

/** Shows the current BedWars map name. */
class MapNameHud : BedwarsTextHud(
    "map_name",
    "BedWars Map Name",
    "Map",
    "The name of the BedWars map you're playing on."
) {
    companion object {
        fun register() {
            HudManager.register(MapNameHud(), Constants.MOD_ID, Constants.MOD_ICON)
        }
    }

    override fun value(example: Boolean): String? =
        BedwarsInfo.mapName() ?: if (example) "Lighthouse" else null
}

package xyz.skidcorp.chubws.features.hud

import org.polyfrost.oneconfig.api.hud.v1.HudManager
import xyz.skidcorp.chubws.utils.Constants

/** Shows the current BedWars mode (Solo, Doubles, 4v4v4v4, ...). */
class GameModeHud : BedwarsTextHud(
    "game_mode",
    "BedWars Game Mode",
    "Mode",
    "The BedWars mode you're playing, like Solo, Doubles or 4v4v4v4."
) {
    companion object {
        fun register() {
            HudManager.register(GameModeHud(), Constants.MOD_ID, Constants.MOD_ICON)
        }
    }

    override fun value(example: Boolean): String? =
        BedwarsInfo.modeName() ?: if (example) "4v4v4v4" else null
}

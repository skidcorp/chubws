package xyz.skidcorp.chubws.features.teammates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import org.polyfrost.compose.composables.PolyBox
import org.polyfrost.compose.composables.PolyColumn
import org.polyfrost.compose.composables.PolyMcText
import org.polyfrost.compose.composables.PolyRow
import org.polyfrost.compose.composables.padding
import org.polyfrost.compose.layout.PolyInsets
import org.polyfrost.compose.mc.McFontQueue
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.oneconfig.api.config.v1.annotations.*
import org.polyfrost.oneconfig.api.hud.v1.Hud
import org.polyfrost.oneconfig.api.hud.v1.HudManager
import xyz.skidcorp.chubws.features.hud.BedwarsTextHud
import xyz.skidcorp.chubws.features.teammates.Teammates.Teammate
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.utils.Constants
import xyz.skidcorp.chubws.utils.removeFormatting
import kotlin.math.ceil

class TeammateHud
    : Hud("${Constants.MOD_ID}_bedwars_teammates.json", "BedWars Teammates", Category.COMBAT)
{
    companion object {
        fun register() {
            HudManager.register(TeammateHud(), Constants.MOD_ID, Constants.MOD_ICON)
        }

        private const val SUBCATEGORY_GENERAL = "General"

        private val UNKNOWN_COLOR = 0xFFAAAAAA.toInt()

        /** The game's own formula for § colors. Its font renderer doesn't exist yet when HUDs are registered. */
        private fun argbOf(code: Char): Int {
            val index = code.digitToInt(16)
            val bright = (index shr 3 and 1) * 85
            val red = (index shr 2 and 1) * 170 + bright + if (index == 6) 85 else 0
            val green = (index shr 1 and 1) * 170 + bright
            val blue = (index and 1) * 170 + bright
            return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
        }

        private val EXAMPLE = listOf(
            Teammate("§cYou", 20f, 20f),
            Teammate("§cAlex", 9f, 20f),
            Teammate("§cNotch", -1f, 20f),
            Teammate("§cSteve", 0f, 20f, dead = true)
        )
    }

    @Switch(
        title = "Show Self",
        description = "List yourself together with your teammates",
        subcategory = SUBCATEGORY_GENERAL
    )
    var showSelf = false

    @Switch(
        title = "Show Dead",
        description = "Keep dead teammates in the list",
        subcategory = SUBCATEGORY_GENERAL
    )
    var showDead = true

    @Slider(
        title = "Max Teammates",
        description = "The most players to list",
        min = 1f, max = 8f,
        step = 1f,
        subcategory = SUBCATEGORY_GENERAL
    )
    var maxTeammates = 4

    private class Line(val name: String, val nameColor: Int, val status: String, val statusColor: Int)

    private var linesState: MutableState<List<Line>> = mutableStateOf(emptyList())

    private fun teammates(example: Boolean): List<Teammate> = when {
        example -> EXAMPLE.drop(if (showSelf) 0 else 1).filter { showDead || !it.dead }.take(maxTeammates)
        PikaGameState.inGame -> Teammates.collect(showSelf, showDead, range = 0f, max = maxTeammates)
        else -> emptyList()
    }

    private fun toLine(teammate: Teammate): Line {
        val (status, statusColor) = when {
            teammate.dead -> "Dead" to BedwarsTextHud.COLOR_BAD
            teammate.health < 0 -> "?" to UNKNOWN_COLOR
            else -> "${ceil(teammate.health).toInt()}❤" to when {
                teammate.health <= teammate.maxHealth * 0.25f -> BedwarsTextHud.COLOR_BAD
                teammate.health <= teammate.maxHealth * 0.5f -> BedwarsTextHud.COLOR_WARN
                else -> BedwarsTextHud.COLOR_GOOD
            }
        }
        // OneConfig's text renderer ignores § color codes, so the color is passed separately
        return Line(teammate.displayName.removeFormatting(), argbOf(teammate.displayName[1]), status, statusColor)
    }

    init {
        padLeft = 4f
        padRight = 4f
        padTop = 4f
        padBottom = 4f
        staticWidth = false
    }

    override val description: String = "Your teammates' health and who is dead in PikaNetwork BedWars."

    override fun update(): Boolean {
        linesState.value = teammates(!isReal || HudManager.isEditing).map(::toLine)
        return true
    }

    override fun updateFrequency(): Long = 50_000_000L

    override fun setup() {
        super.setup()
        update()
    }

    override fun hasBackground(): Boolean = linesState.value.isNotEmpty()

    @Composable
    override fun Content() {
        val lines = linesState.value
        if (lines.isEmpty()) return

        val scale = textScale
        val shadow = showShadow

        PolyBox(modifier = hudBackground().padding(PolyInsets(padLeft, padTop, padRight, padBottom))) {
            PolyColumn(gap = 0f) {
                for (line in lines) {
                    PolyRow(gap = McFontQueue.measureTextWidth(" ", scale)) {
                        PolyMcText(line.name, color = PolyColor(line.nameColor), shadow = shadow, scale = scale)
                        PolyMcText(line.status, color = PolyColor(line.statusColor), shadow = shadow, scale = scale)
                    }
                }
            }
        }
    }

    override fun minimumSize(): Pair<Float, Float> =
        (padLeft + padRight + 2f) to (padTop + padBottom + 2f)

    override fun defaultPosition(): Pair<Float, Float> = 5f to 160f
    override fun multipleInstancesAllowed(): Boolean = true
    override fun deletable(): Boolean = true

    override fun clone(): Hud = (super.clone() as TeammateHud).also {
        it.linesState = mutableStateOf(linesState.value)
    }
}

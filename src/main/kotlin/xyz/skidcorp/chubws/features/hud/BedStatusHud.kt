package xyz.skidcorp.chubws.features.hud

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
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.game.TeamColor
import xyz.skidcorp.chubws.game.TeamStatus
import xyz.skidcorp.chubws.utils.Constants
import xyz.skidcorp.chubws.utils.argbOf

/** Every team in the match and whether its bed still stands. */
class BedStatusHud
    : Hud("${Constants.MOD_ID}_bedwars_bed_status.json", "BedWars Bed Status", Category.COMBAT)
{
    companion object {
        fun register() {
            HudManager.register(BedStatusHud(), Constants.MOD_ID, Constants.MOD_ICON)
        }

        private const val SUBCATEGORY_GENERAL = "General"

        private val GRAY = 0xFFAAAAAA.toInt()

        private val EXAMPLE = mapOf(
            TeamColor.RED to TeamStatus(true),
            TeamColor.BLUE to TeamStatus(false, 2),
            TeamColor.GREEN to TeamStatus(null),
            TeamColor.YELLOW to TeamStatus(false, 0)
        )
    }

    @Switch(
        title = "Show Eliminated",
        description = "Keep teams that are out in the list",
        subcategory = SUBCATEGORY_GENERAL
    )
    var showEliminated = true

    @Switch(
        title = "Mark Own Team",
        description = "Write (You) behind your own team",
        subcategory = SUBCATEGORY_GENERAL
    )
    var markOwnTeam = true

    private class Line(val name: String, val nameColor: Int, val status: String, val statusColor: Int)

    private var linesState: MutableState<List<Line>> = mutableStateOf(emptyList())

    private fun lines(example: Boolean): List<Line> {
        val teams = if (example) EXAMPLE else if (PikaGameState.inGame) PikaGameState.teams else emptyMap()
        val ownTeam = if (example) TeamColor.RED else PikaGameState.ownTeam
        return teams.entries
            .filter { showEliminated || !it.value.eliminated }
            .sortedBy { it.key }
            .map { (team, status) -> toLine(team, status, markOwnTeam && team == ownTeam) }
    }

    private fun toLine(team: TeamColor, status: TeamStatus, own: Boolean): Line {
        val (text, color) = when {
            status.eliminated -> "Out" to GRAY
            status.bedAlive == true -> "✔" to BedwarsTextHud.COLOR_GOOD
            status.bedAlive == false -> "✘" + (status.playersLeft?.let { " $it" } ?: "") to BedwarsTextHud.COLOR_BAD
            else -> "?" to GRAY
        }
        return Line(team.displayName + if (own) " (You)" else "", argbOf(team.code), text, color)
    }

    init {
        padLeft = 4f
        padRight = 4f
        padTop = 4f
        padBottom = 4f
        staticWidth = false
    }

    override val description: String = "Which teams still have their bed in PikaNetwork BedWars."

    override fun update(): Boolean {
        linesState.value = lines(!isReal || HudManager.isEditing)
        return true
    }

    override fun updateFrequency(): Long = 250_000_000L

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

    override fun defaultPosition(): Pair<Float, Float> = 5f to 230f
    override fun multipleInstancesAllowed(): Boolean = true
    override fun deletable(): Boolean = true

    override fun clone(): Hud = (super.clone() as BedStatusHud).also {
        it.linesState = mutableStateOf(linesState.value)
    }
}

package xyz.skidcorp.chubws.features.upgrades

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import org.polyfrost.compose.composables.PolyBox
import org.polyfrost.compose.composables.PolyColumn
import org.polyfrost.compose.composables.PolyMcText
import org.polyfrost.compose.composables.PolyModifier
import org.polyfrost.compose.composables.PolyRow
import org.polyfrost.compose.composables.padding
import org.polyfrost.compose.composables.size
import org.polyfrost.compose.layout.PolyInsets
import org.polyfrost.compose.mc.McFontQueue
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.oneconfig.api.config.v1.annotations.*
import org.polyfrost.oneconfig.api.hud.v1.Hud
import org.polyfrost.oneconfig.api.hud.v1.HudManager
import xyz.skidcorp.chubws.utils.Constants

private val GRAY_ARGB = 0xFFAAAAAA.toInt()

class UpgradesHUD
    : Hud("${Constants.MOD_ID}_bedwars_upgrades_traps.json", "BedWars Upgrades & Traps", Category.COMBAT)
{
    companion object {
        fun register() {
            BedwarsUpgradesTracker.register()
            HudManager.register(UpgradesHUD(), Constants.MOD_ID, Constants.MOD_ICON)
        }

        private const val SUBCATEGORY_GENERAL = "General"
        private const val SUBCATEGORY_FORMATTING = "Formatting"
    }

    @Switch(
        title = "Short Names",
        description = "Use short names (Sharp, Prot, FF, Haste, etc.)",
        subcategory = SUBCATEGORY_GENERAL
    )
    var shortNames = false

    @Switch(
        title = "Roman Numerals",
        description = "Use Roman numerals (I, II, III, IV) instead of numbers",
        subcategory = SUBCATEGORY_GENERAL
    )
    var romanNumerals = true

    @Switch(
        title = "Show Counts",
        description = "Show how many upgrades and traps you have next to each heading",
        subcategory = SUBCATEGORY_GENERAL
    )
    var showCounts = false

    @DraggableList(
        title = "Upgrade Order",
        description = "Drag upgrades into the order they're listed in. Traps are always listed in the order they'll go off.",
        subcategory = SUBCATEGORY_GENERAL
    )
    var upgradeOrder: Array<String> = BedwarsUpgradesService.UPGRADES.toTypedArray()

    @Switch(
        title = "Hide When None",
        description = "Hide the Upgrades or Traps section when it's empty instead of showing \"None\"",
        subcategory = SUBCATEGORY_GENERAL
    )
    var hideWhenNone = false

    @Color(
        title = "Heading Color",
        description = "Color for section headings (Upgrades/Traps)",
        subcategory = SUBCATEGORY_FORMATTING
    )
    var headingColor: PolyColor = PolyColor(0xFF55FFFF.toInt())

    @Color(
        title = "Text Color",
        description = "Color for upgrade and trap names",
        subcategory = SUBCATEGORY_FORMATTING
    )
    var entryColor: PolyColor = PolyColor(0xFFFFFFFF.toInt())

    init {
        BedwarsUpgradesTracker.register()
    }

    private val active: Boolean
        get() = BedwarsUpgradesTracker.inSession

    private fun buildLines(example: Boolean): List<UpgradesLine> {
        if (!example && !active) return emptyList()

        val service = if (example) BedwarsUpgradesService.example() else BedwarsUpgradesTracker.service
        return service.getDisplayLines(shortNames, romanNumerals, upgradeOrder.asList(), showCounts, hideWhenNone)
    }

    private var linesState: MutableState<List<UpgradesLine>> = mutableStateOf(buildLines(true))

    init {
        padLeft = 4f
        padRight = 4f
        padTop = 4f
        padBottom = 4f
        staticWidth = false
    }

    override val description: String = "The team upgrades and traps you bought in PikaNetwork BedWars."

    override fun update(): Boolean {
        linesState.value = buildLines(!isReal || HudManager.isEditing)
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
        val bodyColor = entryColor
        val levelColor = PolyColor(GRAY_ARGB)
        val lineHeight = McFontQueue.measureTextHeight(scale)
        val spaceWidth = McFontQueue.measureTextWidth(" ", scale)

        PolyBox(modifier = hudBackground().padding(PolyInsets(padLeft, padTop, padRight, padBottom))) {
            PolyColumn(gap = 0f) {
                for (line in lines) {
                    when (line.kind) {
                        UpgradesLine.Kind.HEADING ->
                            PolyRow(gap = spaceWidth) {
                                PolyMcText("§l" + line.text, color = headingColor, shadow = shadow, scale = scale)
                                if (line.level != null) {
                                    PolyMcText(line.level, color = levelColor, shadow = shadow, scale = scale)
                                }
                            }

                        UpgradesLine.Kind.ENTRY ->
                            PolyRow(gap = spaceWidth) {
                                PolyMcText(line.text, color = bodyColor, shadow = shadow, scale = scale)
                                if (line.level != null) {
                                    PolyMcText(line.level, color = levelColor, shadow = shadow, scale = scale)
                                }
                            }

                        UpgradesLine.Kind.BLANK ->
                            PolyBox(modifier = PolyModifier.size(1f, lineHeight)) {}
                    }
                }
            }
        }
    }

    override fun minimumSize(): Pair<Float, Float> =
        (padLeft + padRight + 2f) to (padTop + padBottom + 2f)

    override fun defaultPosition(): Pair<Float, Float> = 5f to 65f
    override fun multipleInstancesAllowed(): Boolean = true
    override fun deletable(): Boolean = true

    override fun clone(): Hud = (super.clone() as UpgradesHUD).also {
        it.linesState = mutableStateOf(linesState.value)
        it.upgradeOrder = upgradeOrder.copyOf()
    }
}

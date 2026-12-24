package xyz.skidcorp.chubws.config

import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.annotations.*
import xyz.skidcorp.chubws.features.render.ColoredBeds
import xyz.skidcorp.chubws.utils.Constants
import xyz.skidcorp.chubws.utils.NotifySounds

object ChubwsConfig : Config(
    "${Constants.MOD_ID}.json",
    Constants.MOD_ICON,
    Constants.MOD_NAME,
    Category.QOL
) {
    val DEPENDENCIES: List<Pair<String, List<String>>> = listOf(
        "heightOverlay" to listOf("heightOverlayOpacity"),
        "blockNotify" to listOf("blockNumber", "blockNotifySound"),
        "teammateDeathSound" to listOf("teammateDeathSoundType"),
    )

    fun register() {
        preload()
        for ((condition, dependencies) in DEPENDENCIES) {
            for (dependency in dependencies) {
                addDependency(dependency, condition)
            }
        }
        addCallback("coloredBeds") { ColoredBeds.reloadRenderers() }
        addCallback("blockNotifySound") { NotifySounds.play(blockNotifySound, survivalOnly = false) }
        addCallback("teammateDeathSoundType") { NotifySounds.play(teammateDeathSoundType, survivalOnly = false) }
    }

    @MasterToggle
    var enabled: Boolean = true

    private const val CATEGORY_RESOURCES = "Resources"

    private const val SUBCATEGORY_SHOP = "Shop"

    @Switch(
        title = "Use Middle Click in Shop",
        description = "Your clicks in the BedWars shop buy without picking the item up onto the cursor. Never buys on its own.",
        category = CATEGORY_RESOURCES,
        subcategory = SUBCATEGORY_SHOP
    )
    var middleClickInBedwarsShop = true

    private const val SUBCATEGORY_BEDWARS_RESOURCE_DISPLAY = "Resource Display"

    @Info(
        title = "Resource Display can be edited by clicking Edit HUD in the top left corner",
        category = CATEGORY_RESOURCES,
        subcategory = SUBCATEGORY_BEDWARS_RESOURCE_DISPLAY
    )
    var bedwarsResourceDisplayInfo: Nothing? = null

    private const val SUBCATEGORY_UPGRADES_HUD = "Upgrades HUD"

    @Info(
        title = "Upgrades HUD can be edited by clicking Edit HUD in the top left corner",
        category = CATEGORY_RESOURCES,
        subcategory = SUBCATEGORY_UPGRADES_HUD
    )
    var upgradesHUDInfo: Nothing? = null

    private const val CATEGORY_TEAMMATES = "Teammates"

    private const val SUBCATEGORY_DEATH_SOUND = "Death Sound"

    @Switch(
        title = "Teammate Death Sound",
        description = "Plays a sound when a teammate dies in BedWars.",
        category = CATEGORY_TEAMMATES,
        subcategory = SUBCATEGORY_DEATH_SOUND
    )
    var teammateDeathSound = false

    @Dropdown(
        title = "Teammate Death Sound Type",
        description = "Choose what sound to play when a teammate dies.",
        options = ["Ding", "Golem Hit", "Blaze Hit", "Anvil Land", "Horse Death", "Ghast Scream", "Guardian Floop", "Cat Meow", "Dog Bark"],
        category = CATEGORY_TEAMMATES,
        subcategory = SUBCATEGORY_DEATH_SOUND
    )
    var teammateDeathSoundType = 1

    private const val SUBCATEGORY_TEAMMATE_HUD = "Teammate HUD"

    @Info(
        title = "Teammate HUD can be edited by clicking Edit HUD in the top left corner",
        category = CATEGORY_TEAMMATES,
        subcategory = SUBCATEGORY_TEAMMATE_HUD
    )
    var teammateHudInfo: Nothing? = null

    private const val CATEGORY_LOCATION = "Location"

    private const val SUBCATEGORY_BLOCK_NOTIFIER = "Block Notifier"

    @Switch(
        title = "Notify When Blocks Run Out",
        description = "Play a sound when your blocks are running low, and again when the last one is gone.",
        category = CATEGORY_LOCATION,
        subcategory = SUBCATEGORY_BLOCK_NOTIFIER
    )
    var blockNotify = false

    @Slider(
        title = "Warn At (Blocks Left)",
        description = "Play the sound when the blocks in your hand drop to this number or less.",
        min = 1f, max = 20f,
        step = 1f,
        category = CATEGORY_LOCATION,
        subcategory = SUBCATEGORY_BLOCK_NOTIFIER
    )
    var blockNumber = 10

    @Dropdown(
        title = "Block Notify Sound",
        description = "Choose what sound to play.",
        options = ["Ding", "Golem Hit", "Blaze Hit", "Anvil Land", "Horse Death", "Ghast Scream", "Guardian Floop", "Cat Meow", "Dog Bark"],
        category = CATEGORY_LOCATION,
        subcategory = SUBCATEGORY_BLOCK_NOTIFIER
    )
    var blockNotifySound = 0

    private const val SUBCATEGORY_LOCATION_HUDS = "Location HUDs"

    @Info(
        title = "Bed Status, Height Limit, Map Name and Game Mode HUDs can be added by clicking Edit HUD in the top left corner",
        category = CATEGORY_LOCATION,
        subcategory = SUBCATEGORY_LOCATION_HUDS
    )
    var infoHudsInfo: Nothing? = null

    private const val CATEGORY_POTION_EFFECTS = "Potion Effects"

    private const val SUBCATEGORY_MINING_FATIGUE = "Mining Fatigue"

    @Switch(
        title = "Notify Mining Fatigue",
        description = "Send a notification when you get mining fatigue.",
        category = CATEGORY_POTION_EFFECTS,
        subcategory = SUBCATEGORY_MINING_FATIGUE
    )
    var notifyMiningFatigue = true

    private const val CATEGORY_RESTYLERS = "Restylers"

    private const val SUBCATEGORY_HEIGHT_OVERLAY = "Height Overlay"

    @Switch(
        title = "Height Overlay",
        description = "Darken blocks on height limit in BedWars",
        category = CATEGORY_RESTYLERS,
        subcategory = SUBCATEGORY_HEIGHT_OVERLAY
    )
    var heightOverlay = true

    @Slider(
        title = "Opacity (%)",
        description = "How dark the blocks at the height limit are in BedWars",
        min = 0f, max = 100f,
        step = 1f,
        category = CATEGORY_RESTYLERS,
        subcategory = SUBCATEGORY_HEIGHT_OVERLAY
    )
    var heightOverlayOpacity = 67

    @Slider(
        title = "Build Limit Y (0 = Unknown)",
        description = "First Y level where PikaNetwork refuses blocks on the maps you play. The server doesn't publish it, so the overlay and the Height Limit HUD stay hidden until it is known.",
        min = 0f, max = 256f,
        step = 1f,
        category = CATEGORY_RESTYLERS,
        subcategory = SUBCATEGORY_HEIGHT_OVERLAY
    )
    var heightLimitY = 0

    private const val SUBCATEGORY_COLORED_BEDS = "Colored Beds"

    @Switch(
        title = "Colored Beds",
        description = "Make beds a different color depending on the team they are on.",
        category = CATEGORY_RESTYLERS,
        subcategory = SUBCATEGORY_COLORED_BEDS
    )
    var coloredBeds = true

    @Switch(
        title = "Bed Labels",
        description = "Show the team's name in its color above each bed.",
        category = CATEGORY_RESTYLERS,
        subcategory = SUBCATEGORY_COLORED_BEDS
    )
    var bedLabels = true

    private const val SUBCATEGORY_HEARTS = "Hardcore Hearts"

    @Switch(
        title = "Hardcore Hearts When Bed Is Broken",
        description = "Show hardcore hearts after your bed is destroyed in BedWars, as a reminder that you won't respawn.",
        category = CATEGORY_RESTYLERS,
        subcategory = SUBCATEGORY_HEARTS
    )
    var hardcoreHearts = true

    private const val SUBCATEGORY_HIDE_ARMOR = "Hide Armor"

    @Switch(
        title = "Hide Armor",
        description = "Hide leather armor in BedWars games.",
        category = CATEGORY_RESTYLERS,
        subcategory = SUBCATEGORY_HIDE_ARMOR
    )
    var hideArmor = false

    private const val CATEGORY_DEBUG = "Debug"

    @Info(
        title = "Probably should stay disabled",
        category = CATEGORY_DEBUG,
    )
    var debugModeInfo: Nothing? = null

    @Switch(
        title = "Debug Mode",
        category = CATEGORY_DEBUG,
    )
    var debugModeEnabled = false
        get() = enabled && field

    @Slider(
        title = "Debug Mode Height",
        min = 0f, max = 100f,
        step = 1f,
        category = CATEGORY_DEBUG
    )
    var debugModeHeight = 100
}

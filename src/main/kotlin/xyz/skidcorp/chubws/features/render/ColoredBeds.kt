package xyz.skidcorp.chubws.features.render

import net.minecraft.block.BlockBed
import net.minecraft.block.BlockCarpet
import net.minecraft.block.BlockColored
import net.minecraft.block.BlockDirectional
import net.minecraft.block.BlockStainedGlass
import net.minecraft.block.BlockStainedGlassPane
import net.minecraft.block.state.IBlockState
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.WorldClient
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.renderer.block.model.BlockFaceUV
import net.minecraft.client.renderer.block.model.BlockPartFace
import net.minecraft.client.renderer.block.model.BlockPartRotation
import net.minecraft.client.renderer.block.model.BreakingFour
import net.minecraft.client.renderer.block.model.FaceBakery
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.IBakedModel
import net.minecraft.client.resources.model.ModelRotation
import net.minecraft.client.resources.model.SimpleBakedModel
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.EnumDyeColor
import net.minecraft.item.ItemArmor
import net.minecraft.util.BlockPos
import net.minecraft.util.EnumFacing
import net.minecraft.util.Vec3
import org.lwjgl.util.vector.Vector3f
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.detector.PikaGameDetector
import xyz.skidcorp.chubws.event.ClientTickEvents
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.game.TeamColor
import java.util.concurrent.ConcurrentHashMap

/** What was seen around each bed, as counts per team. */
class BedEvidence<T> {
    /** Shopkeepers, who wear their team's armor and have its color in their bold name. */
    val keepers = HashMap<T, MutableMap<TeamColor, Int>>()
    /** Players when the match started, and later on. */
    val spawns = HashMap<T, MutableMap<TeamColor, Int>>()
    val sightings = HashMap<T, MutableMap<TeamColor, Int>>()
    val wool = HashMap<T, MutableMap<TeamColor, Int>>()
    /** Clay, glass and carpet. */
    val dyes = HashMap<T, MutableMap<TeamColor, Int>>()

    fun clear() = listOf(keepers, spawns, sightings, wool, dyes).forEach { it.clear() }
}

/** Decides which team a bed belongs to. A team has one bed, and a bed one team. */
object BedTeams {
    const val ARMOR_WEIGHT = 3
    private const val MIN_WOOL = 5
    private const val MIN_DYED_BLOCKS = 4
    private const val MIN_SIGHTINGS = 5

    private val BOLD = Regex("§([0-9a-f])(?:§[0-9a-fk-or])*?§l", RegexOption.IGNORE_CASE)

    // Chat, wool and plain dye colors, as armor can use any of them
    private val ARMOR_COLORS = mapOf(
        TeamColor.RED to intArrayOf(0xFF5555, 0xFF0000, 0x993333),
        TeamColor.BLUE to intArrayOf(0x5555FF, 0x0000FF, 0x334CB2),
        TeamColor.GREEN to intArrayOf(0x55FF55, 0x00FF00, 0x008000, 0x7FCC19, 0x667F33),
        TeamColor.YELLOW to intArrayOf(0xFFFF55, 0xFFFF00, 0xE5E533),
        TeamColor.AQUA to intArrayOf(0x55FFFF, 0x00FFFF, 0x6699D8, 0x4C7F99),
        TeamColor.WHITE to intArrayOf(0xFFFFFF),
        TeamColor.PINK to intArrayOf(0xFF55FF, 0xFF00FF, 0xF27FA5, 0xFF69B4),
        TeamColor.GRAY to intArrayOf(0x555555, 0x808080, 0x4C4C4C, 0x999999)
    )

    fun ofArmor(rgb: Int): TeamColor = ARMOR_COLORS.minByOrNull { (_, colors) -> colors.minOf { distance(it, rgb) } }!!.key

    fun ofBoldName(formatted: String): TeamColor? {
        val code = BOLD.find(formatted)?.groupValues?.get(1)?.lowercase()?.single()
        return TeamColor.entries.firstOrNull { it.code == code }
    }

    private fun distance(a: Int, b: Int): Int = intArrayOf(16, 8, 0).sumOf {
        val difference = (a shr it and 0xFF) - (b shr it and 0xFF)
        difference * difference
    }

    /** Best evidence first. [teams] are the teams in this match, empty if unknown. */
    fun <T> resolve(beds: Set<T>, teams: Set<TeamColor>, evidence: BedEvidence<T>): Map<T, TeamColor> {
        val result = HashMap<T, TeamColor>()

        fun add(seen: Map<T, Map<TeamColor, Int>>, decide: (Map<TeamColor, Int>) -> TeamColor?) {
            val claims = seen.filterKeys { it !in result }.mapValues { (_, counts) ->
                decide(counts.filter { (team, count) ->
                    count > 0 && team !in result.values && (teams.isEmpty() || team in teams)
                })
            }
            val times = claims.values.groupingBy { it }.eachCount()
            for ((bed, team) in claims) if (team != null && times[team] == 1) result[bed] = team
        }

        add(distinctive(evidence.keepers), ::majority)
        add(evidence.spawns, ::majority)
        add(distinctive(evidence.wool)) { counts -> majority(counts.filterValues { it >= MIN_WOOL }) }
        add(distinctive(evidence.dyes), ::dominant)
        add(evidence.sightings) { counts -> majority(counts.filterValues { it >= MIN_SIGHTINGS }) }

        val lastBed = (beds - result.keys).singleOrNull()
        val lastTeam = (teams - result.values.toSet()).singleOrNull()
        if (beds.size == teams.size && lastBed != null && lastTeam != null) result[lastBed] = lastTeam
        return result
    }

    /** Bases are built alike, so only what a base has more of than every other one tells its team. */
    private fun <T> distinctive(seen: Map<T, Map<TeamColor, Int>>): Map<T, Map<TeamColor, Int>> =
        seen.mapValues { (bed, counts) ->
            counts.mapValues { (team, count) ->
                count - (seen.maxOfOrNull { (other, theirs) -> if (other == bed) 0 else theirs[team] ?: 0 } ?: 0)
            }
        }

    private fun majority(counts: Map<TeamColor, Int>): TeamColor? {
        val best = counts.maxByOrNull { it.value } ?: return null
        return best.key.takeIf { counts.values.count { it == best.value } == 1 }
    }

    /** The team with at least twice as many dyed blocks as any other. */
    fun dominant(counts: Map<TeamColor, Int>): TeamColor? {
        val sorted = counts.entries.sortedByDescending { it.value }
        val first = sorted.firstOrNull() ?: return null
        val second = sorted.getOrNull(1)?.value ?: 0
        return first.key.takeIf { first.value >= MIN_DYED_BLOCKS && first.value >= second * 2 }
    }
}

/**
 * Colors beds by team. Nothing the server sends says whose bed is whose, so it is worked out from the
 * shopkeepers, players and dyed blocks around each bed, see [BedTeams]. Beds we can't tell yet stay vanilla.
 */
object ColoredBeds {
    private const val UPDATE_INTERVAL_TICKS = 20

    /** Players are still at their own base this long after the start. */
    private const val SPAWN_TICKS = 200
    private const val SPAWN_RADIUS = 32.0
    private const val DYE_RADIUS = 16
    private const val DYE_HEIGHT = 8
    private const val DEFEND_RADIUS = 16.0

    private val DYES = mapOf(
        EnumDyeColor.RED to TeamColor.RED,
        EnumDyeColor.BLUE to TeamColor.BLUE,
        EnumDyeColor.GREEN to TeamColor.GREEN,
        EnumDyeColor.LIME to TeamColor.GREEN,
        EnumDyeColor.YELLOW to TeamColor.YELLOW,
        EnumDyeColor.CYAN to TeamColor.AQUA,
        EnumDyeColor.LIGHT_BLUE to TeamColor.AQUA,
        EnumDyeColor.WHITE to TeamColor.WHITE,
        EnumDyeColor.PINK to TeamColor.PINK,
        EnumDyeColor.MAGENTA to TeamColor.PINK,
        EnumDyeColor.GRAY to TeamColor.GRAY,
        EnumDyeColor.SILVER to TeamColor.GRAY
    )

    /** Every bed block that was rendered. Filled by the chunk building threads. */
    private val seenBeds: MutableSet<BlockPos> = ConcurrentHashMap.newKeySet()

    /** Team of each bed block, both halves. Replaced as a whole, so the chunk building threads can read it. */
    @Volatile
    private var bedTeams: Map<BlockPos, TeamColor> = emptyMap()

    /** The middle of each bed we know the team of. */
    var bedCenters: Map<Vec3, TeamColor> = emptyMap()
        private set

    // Keyed by the head of the bed
    private val knownHeads = HashSet<BlockPos>()
    private val evidence = BedEvidence<BlockPos>()
    private val lastScan = HashMap<BlockPos, Int>()

    private var world: WorldClient? = null
    private var matchId: Int? = null
    private var matchTicks = 0

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    private fun onTick(mc: Minecraft) {
        if (mc.theWorld !== world) {
            world = mc.theWorld
            seenBeds.clear()
            forgetTeams()
        }
        val world = mc.theWorld ?: return
        if (!(ChubwsConfig.coloredBeds || ChubwsConfig.bedLabels) || !PikaGameState.inGame) return

        if (matchId != PikaGameState.matchId) {
            matchId = PikaGameState.matchId
            matchTicks = 0
            forgetTeams()
        }
        if (matchTicks++ % UPDATE_INTERVAL_TICKS != 0) return

        val heads = seenBeds.mapNotNullTo(HashSet()) { headOf(world, it) }
        knownHeads.addAll(heads)
        if (matchTicks <= SPAWN_TICKS) countPlayers(mc, heads, SPAWN_RADIUS, evidence.spawns)
        else countPlayers(mc, heads, DEFEND_RADIUS, evidence.sightings)
        findShopkeepers(mc, heads)

        // One base at a time, as a scan reads thousands of blocks
        heads.minByOrNull { lastScan[it] ?: -1 }?.let { head ->
            lastScan[head] = matchTicks
            scanBlocks(world, head)
        }
        apply(mc, world, BedTeams.resolve(knownHeads, PikaGameState.teams.keys, evidence))
    }

    private fun forgetTeams() {
        bedTeams = emptyMap()
        bedCenters = emptyMap()
        knownHeads.clear()
        evidence.clear()
        lastScan.clear()
    }

    private fun headOf(world: WorldClient, pos: BlockPos): BlockPos? {
        val state = world.getBlockState(pos)
        if (state.block != Blocks.bed) return null
        return if (state.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD) pos else pos.offset(state.getValue(BlockDirectional.FACING))
    }

    private fun countPlayers(
        mc: Minecraft,
        heads: Set<BlockPos>,
        radius: Double,
        counts: HashMap<BlockPos, MutableMap<TeamColor, Int>>
    ) {
        for (player in mc.theWorld.playerEntities) {
            val team = mc.netHandler?.getPlayerInfo(player.uniqueID)?.let(PikaGameDetector::teamOf) ?: continue
            val head = heads.minByOrNull { player.getDistanceSq(it) } ?: return
            if (player.getDistanceSq(head) > radius * radius) continue
            counts.getOrPut(head) { HashMap() }.merge(team, 1, Int::plus)
        }
    }

    private fun findShopkeepers(mc: Minecraft, heads: Set<BlockPos>) {
        val seen = HashMap<BlockPos, HashMap<TeamColor, Int>>()
        for (entity in mc.theWorld.loadedEntityList) {
            if (entity !is EntityLivingBase || !isNpc(mc, entity)) continue
            val head = heads.minByOrNull { entity.getDistanceSq(it) } ?: return
            if (entity.getDistanceSq(head) > SPAWN_RADIUS * SPAWN_RADIUS) continue

            val counts = seen.getOrPut(head) { HashMap() }
            armorTeam(entity)?.let { counts.merge(it, BedTeams.ARMOR_WEIGHT, Int::plus) }
            BedTeams.ofBoldName(entity.displayName.formattedText)?.let { counts.merge(it, 1, Int::plus) }
        }
        for ((head, counts) in seen) keepHighest(evidence.keepers, head, counts)
    }

    /** Players wear their team's armor too, but visit other bases. Server-side NPCs have version 2 UUIDs or aren't in the tab list. */
    private fun isNpc(mc: Minecraft, entity: EntityLivingBase): Boolean =
        entity !is EntityPlayer || entity.uniqueID.version() == 2 || mc.netHandler?.getPlayerInfo(entity.uniqueID) == null

    private fun armorTeam(entity: EntityLivingBase): TeamColor? = (1..4).firstNotNullOfOrNull { slot ->
        val stack = entity.getEquipmentInSlot(slot)
        val armor = stack?.item as? ItemArmor
        if (armor != null && armor.armorMaterial == ItemArmor.ArmorMaterial.LEATHER && armor.hasColor(stack)) BedTeams.ofArmor(armor.getColor(stack)) else null
    }

    /** Far away chunks and entities are missing, so never lose what was seen before. */
    private fun keepHighest(known: HashMap<BlockPos, MutableMap<TeamColor, Int>>, head: BlockPos, counts: Map<TeamColor, Int>) {
        val best = known.getOrPut(head) { HashMap() }
        for ((team, count) in counts) best.merge(team, count, ::maxOf)
    }

    private fun scanBlocks(world: WorldClient, head: BlockPos) {
        val wool = HashMap<TeamColor, Int>()
        val dyes = HashMap<TeamColor, Int>()
        for (pos in BlockPos.getAllInBoxMutable(head.add(-DYE_RADIUS, -DYE_HEIGHT, -DYE_RADIUS), head.add(DYE_RADIUS, DYE_HEIGHT, DYE_RADIUS))) {
            val state = world.getBlockState(pos)
            val dye = when (state.block) {
                Blocks.wool, Blocks.stained_hardened_clay -> state.getValue(BlockColored.COLOR)
                Blocks.stained_glass -> state.getValue(BlockStainedGlass.COLOR)
                Blocks.stained_glass_pane -> state.getValue(BlockStainedGlassPane.COLOR)
                Blocks.carpet -> state.getValue(BlockCarpet.COLOR)
                else -> continue
            }
            DYES[dye]?.let { (if (state.block == Blocks.wool) wool else dyes).merge(it, 1, Int::plus) }
        }
        keepHighest(evidence.wool, head, wool)
        keepHighest(evidence.dyes, head, dyes)
    }

    private fun apply(mc: Minecraft, world: WorldClient, headTeams: Map<BlockPos, TeamColor>) {
        val teams = HashMap<BlockPos, TeamColor>()
        val centers = HashMap<Vec3, TeamColor>()
        for ((head, team) in headTeams) {
            val state = world.getBlockState(head)
            if (state.block != Blocks.bed) continue
            teams[head] = team
            val foot = head.offset(state.getValue(BlockDirectional.FACING).opposite)
            teams[foot] = team
            centers[Vec3((head.x + foot.x + 1) / 2.0, head.y.toDouble(), (head.z + foot.z + 1) / 2.0)] = team
        }
        bedCenters = centers
        val previous = bedTeams
        if (teams == previous) return
        bedTeams = teams
        for (pos in teams.keys + previous.keys) {
            if (teams[pos] != previous[pos]) mc.renderGlobal.markBlockForUpdate(pos)
        }
    }

    fun reloadRenderers() {
        val mc = Minecraft.getMinecraft()
        mc.addScheduledTask(Runnable { mc.renderGlobal.loadRenderers() })
    }

    private const val OAK = "minecraft:blocks/planks_oak"
    const val COLORED_BED = "chubws:beds/"
    private val faceBakery = FaceBakery()
    private val states: HashMap<IBlockState, Array<IBakedModel?>> by lazy {
        HashMap<IBlockState, Array<IBakedModel?>>().apply {
            for (state in Blocks.bed.blockState.validStates) put(state, arrayOfNulls(TeamColor.entries.size))
        }
    }

    @JvmStatic
    fun getBedModel(state: IBlockState?, pos: BlockPos?, model: IBakedModel): IBakedModel? {
        if (pos == null || state == null) return null
        if (state.block != Blocks.bed) return null
        val models = states[state] ?: return null
        val key = BlockPos(pos)
        seenBeds.add(key)
        if (!ChubwsConfig.coloredBeds) return null
        val team = bedTeams[key] ?: return null
        models[team.ordinal]?.let { return it }
        val quads = ArrayList<BakedQuad>()
        val faceQuads: List<MutableList<BakedQuad>> = EnumFacing.values().map { ArrayList<BakedQuad>() }
        val facing = state.getValue(BlockDirectional.FACING)
        val bedPart = state.getValue(BlockBed.PART)
        val bedTexture = COLORED_BED + team.texture
        val textureMap = Minecraft.getMinecraft().textureMapBlocks
        val particles = textureMap.getAtlasSprite(bedTexture)
        for (quad in model.getFaceQuads(facing)) {
            faceQuads[quad.face.ordinal].add(BreakingFour(quad, particles))
        }
        val rotation = ModelRotation.getModelRotation(0, facing.horizontalIndex * 90 - 180)
        val footPadding = if (bedPart == BlockBed.EnumPartType.FOOT) 16f else 0f
        val m = 0.25f
        fun quad(from: Vector3f, to: Vector3f, face: EnumFacing, texture: String, uv: FloatArray, uvRotation: Int, sprite: TextureAtlasSprite) =
            faceBakery.makeBakedQuad(from, to, BlockPartFace(face, -1, texture, BlockFaceUV(uv, uvRotation)), sprite, face, rotation, BlockPartRotation(Vector3f(8f, 0f, 8f), EnumFacing.Axis.Y, 0f, false), false, true)
        quads.add(quad(Vector3f(0f, 3f, 0f), Vector3f(16f, 3f, 16f), EnumFacing.DOWN, OAK, floatArrayOf(0f, 0f, 16f, 16f), 0, textureMap.getAtlasSprite(OAK)))
        if (bedPart != BlockBed.EnumPartType.FOOT) {
            quads.add(quad(Vector3f(0f, 0f, 0f), Vector3f(16f, 9f, 0f), EnumFacing.NORTH, bedTexture, floatArrayOf(25f * m, 9f * m, 9f * m, 0f), 0, particles))
        } else {
            quads.add(quad(Vector3f(0f, 0f, 16f), Vector3f(16f, 9f, 16f), EnumFacing.SOUTH, bedTexture, floatArrayOf(25f * m, 50f * m, 9f * m, 41f * m), 180, particles))
        }
        quads.add(quad(Vector3f(0f, 9f, 0f), Vector3f(16f, 9f, 16f), EnumFacing.UP, bedTexture, floatArrayOf(9f * m, 9f * m + footPadding * m, 25f * m, 25f * m + footPadding * m), 0, particles))
        quads.add(quad(Vector3f(0f, 0f, 0f), Vector3f(0f, 9f, 16f), EnumFacing.WEST, bedTexture, floatArrayOf(0f, 9f * m + footPadding * m, 9f * m, 25f * m + footPadding * m), 270, particles))
        quads.add(quad(Vector3f(16f, 0f, 0f), Vector3f(16f, 9f, 16f), EnumFacing.EAST, bedTexture, floatArrayOf(25f * m, 9f * m + footPadding * m, 34f * m, 25f * m + footPadding * m), 90, particles))
        return SimpleBakedModel(quads, faceQuads, true, false, particles, model.itemCameraTransforms).also { models[team.ordinal] = it }
    }

    /** Particles only know the block state, so use the bed the player is looking at. */
    @JvmStatic
    fun getParticleTexture(state: IBlockState): TextureAtlasSprite? {
        if (!ChubwsConfig.coloredBeds || state.block != Blocks.bed) return null
        val mc = Minecraft.getMinecraft()
        val team = bedTeams[mc.objectMouseOver?.blockPos ?: return null] ?: return null
        return mc.textureMapBlocks.getAtlasSprite(COLORED_BED + team.texture)
    }

    @JvmStatic
    fun reloadModels() {
        for (models in states.values) models.fill(null)
    }
}

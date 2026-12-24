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
import net.minecraft.init.Blocks
import net.minecraft.item.EnumDyeColor
import net.minecraft.util.BlockPos
import net.minecraft.util.EnumFacing
import org.lwjgl.util.vector.Vector3f
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.detector.PikaGameDetector
import xyz.skidcorp.chubws.event.ClientTickEvents
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.game.TeamColor
import java.util.concurrent.ConcurrentHashMap

/** Decides which team a bed belongs to. A team has one bed, and a bed one team. */
object BedTeams {
    private const val MIN_DYED_BLOCKS = 4
    private const val MIN_SIGHTINGS = 5

    /** The team with at least twice as many dyed blocks as any other. */
    fun dominant(counts: Map<TeamColor, Int>): TeamColor? {
        val sorted = counts.entries.sortedByDescending { it.value }
        val first = sorted.firstOrNull() ?: return null
        val second = sorted.getOrNull(1)?.value ?: 0
        return first.key.takeIf { first.value >= MIN_DYED_BLOCKS && first.value >= second * 2 }
    }

    /**
     * Best evidence first: [spawns] are the players near each bed when the match started, [dyes] the dyed blocks of
     * every base, [sightings] the players near it later on. [teams] are the teams in this match, empty if unknown.
     */
    fun <T> resolve(
        beds: Set<T>,
        teams: Set<TeamColor>,
        spawns: Map<T, Map<TeamColor, Int>>,
        dyes: Map<T, Map<TeamColor, Int>>,
        sightings: Map<T, Map<TeamColor, Int>>
    ): Map<T, TeamColor> {
        val result = HashMap<T, TeamColor>()
        fun open(counts: Map<TeamColor, Int>) =
            counts.filterKeys { it !in result.values && (teams.isEmpty() || it in teams) }

        fun add(claims: Map<T, TeamColor?>) {
            val times = claims.values.groupingBy { it }.eachCount()
            for ((bed, team) in claims) if (team != null && times[team] == 1) result[bed] = team
        }

        add(spawns.mapValues { (_, counts) -> majority(open(counts)) })

        // Bases are built alike, so only what a base has more of than every other one tells its team
        add(dyes.filterKeys { it !in result }.mapValues { (bed, counts) ->
            dominant(open(counts).mapValues { (team, count) ->
                count - (dyes.maxOfOrNull { (other, theirs) -> if (other == bed) 0 else theirs[team] ?: 0 } ?: 0)
            })
        })

        add(sightings.filterKeys { it !in result }.mapValues { (_, counts) ->
            majority(open(counts).filterValues { it >= MIN_SIGHTINGS })
        })

        val lastBed = (beds - result.keys).singleOrNull()
        val lastTeam = (teams - result.values.toSet()).singleOrNull()
        if (beds.size == teams.size && lastBed != null && lastTeam != null) result[lastBed] = lastTeam
        return result
    }

    private fun majority(counts: Map<TeamColor, Int>): TeamColor? {
        val best = counts.maxByOrNull { it.value } ?: return null
        return best.key.takeIf { counts.values.count { it == best.value } == 1 }
    }
}

/**
 * Colors beds by team. Nothing the server sends says whose bed is whose, so it is worked out from the
 * players and dyed blocks around each bed, see [BedTeams]. Beds we can't tell yet stay vanilla.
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

    // Keyed by the head of the bed
    private val knownHeads = HashSet<BlockPos>()
    private val spawns = HashMap<BlockPos, HashMap<TeamColor, Int>>()
    private val sightings = HashMap<BlockPos, HashMap<TeamColor, Int>>()
    private val dyes = HashMap<BlockPos, HashMap<TeamColor, Int>>()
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
        if (!ChubwsConfig.coloredBeds || !PikaGameState.inGame) return

        if (matchId != PikaGameState.matchId) {
            matchId = PikaGameState.matchId
            matchTicks = 0
            forgetTeams()
        }
        if (matchTicks++ % UPDATE_INTERVAL_TICKS != 0) return

        val heads = seenBeds.mapNotNullTo(HashSet()) { headOf(world, it) }
        knownHeads.addAll(heads)
        if (matchTicks <= SPAWN_TICKS) countPlayers(mc, heads, SPAWN_RADIUS, spawns)
        else countPlayers(mc, heads, DEFEND_RADIUS, sightings)

        // One base at a time, as a scan reads thousands of blocks
        heads.minByOrNull { lastScan[it] ?: -1 }?.let { head ->
            lastScan[head] = matchTicks
            val known = dyes.getOrPut(head) { HashMap() }
            // Far away chunks read as air, so never lose what was seen before
            for ((team, count) in countDyes(world, head)) known.merge(team, count, ::maxOf)
        }
        apply(mc, world, BedTeams.resolve(knownHeads, PikaGameState.teams.keys, spawns, dyes, sightings))
    }

    private fun forgetTeams() {
        bedTeams = emptyMap()
        knownHeads.clear()
        spawns.clear()
        sightings.clear()
        dyes.clear()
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
        counts: HashMap<BlockPos, HashMap<TeamColor, Int>>
    ) {
        for (player in mc.theWorld.playerEntities) {
            val team = mc.netHandler?.getPlayerInfo(player.uniqueID)?.let(PikaGameDetector::teamOf) ?: continue
            val head = heads.minByOrNull { player.getDistanceSq(it) } ?: return
            if (player.getDistanceSq(head) > radius * radius) continue
            counts.getOrPut(head) { HashMap() }.merge(team, 1, Int::plus)
        }
    }

    private fun countDyes(world: WorldClient, head: BlockPos): Map<TeamColor, Int> {
        val counts = HashMap<TeamColor, Int>()
        for (pos in BlockPos.getAllInBoxMutable(head.add(-DYE_RADIUS, -DYE_HEIGHT, -DYE_RADIUS), head.add(DYE_RADIUS, DYE_HEIGHT, DYE_RADIUS))) {
            val state = world.getBlockState(pos)
            val dye = when (state.block) {
                Blocks.wool, Blocks.stained_hardened_clay -> state.getValue(BlockColored.COLOR)
                Blocks.stained_glass -> state.getValue(BlockStainedGlass.COLOR)
                Blocks.stained_glass_pane -> state.getValue(BlockStainedGlassPane.COLOR)
                Blocks.carpet -> state.getValue(BlockCarpet.COLOR)
                else -> continue
            }
            DYES[dye]?.let { counts.merge(it, 1, Int::plus) }
        }
        return counts
    }

    private fun apply(mc: Minecraft, world: WorldClient, headTeams: Map<BlockPos, TeamColor>) {
        val teams = HashMap<BlockPos, TeamColor>()
        for ((head, team) in headTeams) {
            val state = world.getBlockState(head)
            if (state.block != Blocks.bed) continue
            teams[head] = team
            teams[head.offset(state.getValue(BlockDirectional.FACING).opposite)] = team
        }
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
        if (!ChubwsConfig.coloredBeds) return null
        if (pos == null || state == null) return null
        if (state.block != Blocks.bed) return null
        val models = states[state] ?: return null
        val key = BlockPos(pos)
        seenBeds.add(key)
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

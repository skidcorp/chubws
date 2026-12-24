package xyz.skidcorp.chubws.features.render

import net.minecraft.block.BlockBed
import net.minecraft.block.BlockColored
import net.minecraft.block.BlockDirectional
import net.minecraft.block.BlockStainedGlass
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

/** Decides which team a bed belongs to. */
object BedTeams {
    private const val MIN_DYED_BLOCKS = 4

    /** The team with at least twice as many dyed blocks as any other. */
    fun dominant(counts: Map<TeamColor, Int>): TeamColor? {
        val sorted = counts.entries.sortedByDescending { it.value }
        val first = sorted.firstOrNull() ?: return null
        val second = sorted.getOrNull(1)?.value ?: 0
        return first.key.takeIf { first.value >= MIN_DYED_BLOCKS && first.value >= second * 2 }
    }

    /** Players beat dyed blocks. A team has one bed, so when two beds claim the same team neither gets it. */
    fun <T> resolve(playerVotes: Map<T, Map<TeamColor, Int>>, dyeGuesses: Map<T, TeamColor>): Map<T, TeamColor> {
        val byPlayers = unique(playerVotes.mapNotNull { (bed, votes) ->
            val best = votes.maxByOrNull { it.value } ?: return@mapNotNull null
            if (votes.any { it.key != best.key && it.value == best.value }) null else bed to best.key
        }.toMap())
        val byDyes = dyeGuesses.filter { (bed, team) -> bed !in byPlayers && team !in byPlayers.values }
        return byPlayers + unique(byDyes)
    }

    private fun <T> unique(teams: Map<T, TeamColor>): Map<T, TeamColor> {
        val claims = teams.values.groupingBy { it }.eachCount()
        return teams.filterValues { claims[it] == 1 }
    }
}

/**
 * Colors beds by team. Nothing the server sends says whose bed is whose, so a bed gets the team whose players
 * stand around it when the match starts, or else the team whose dyed blocks surround it. Beds we can't tell stay vanilla.
 */
object ColoredBeds {
    private const val UPDATE_INTERVAL_TICKS = 20

    /** Players are still at their own base this long after the start. */
    private const val SPAWN_TICKS = 200
    private const val SPAWN_RADIUS = 32.0
    private const val DYE_RADIUS = 6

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
    private val playerVotes = HashMap<BlockPos, HashMap<TeamColor, Int>>()
    private val dyeGuesses = HashMap<BlockPos, TeamColor>()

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
        if (matchTicks <= SPAWN_TICKS) countPlayers(mc, heads)
        for (head in heads) {
            if (head !in dyeGuesses) BedTeams.dominant(countDyes(world, head))?.let { dyeGuesses[head] = it }
        }
        apply(mc, world, BedTeams.resolve(playerVotes, dyeGuesses))
    }

    private fun forgetTeams() {
        bedTeams = emptyMap()
        playerVotes.clear()
        dyeGuesses.clear()
    }

    private fun headOf(world: WorldClient, pos: BlockPos): BlockPos? {
        val state = world.getBlockState(pos)
        if (state.block != Blocks.bed) return null
        return if (state.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD) pos else pos.offset(state.getValue(BlockDirectional.FACING))
    }

    private fun countPlayers(mc: Minecraft, heads: Set<BlockPos>) {
        for (player in mc.theWorld.playerEntities) {
            val team = mc.netHandler?.getPlayerInfo(player.uniqueID)?.let(PikaGameDetector::teamOf) ?: continue
            val head = heads.minByOrNull { player.getDistanceSq(it) } ?: return
            if (player.getDistanceSq(head) > SPAWN_RADIUS * SPAWN_RADIUS) continue
            playerVotes.getOrPut(head) { HashMap() }.merge(team, 1, Int::plus)
        }
    }

    private fun countDyes(world: WorldClient, head: BlockPos): Map<TeamColor, Int> {
        val counts = HashMap<TeamColor, Int>()
        for (pos in BlockPos.getAllInBoxMutable(head.add(-DYE_RADIUS, -3, -DYE_RADIUS), head.add(DYE_RADIUS, 3, DYE_RADIUS))) {
            val state = world.getBlockState(pos)
            val dye = when (state.block) {
                Blocks.wool, Blocks.stained_hardened_clay -> state.getValue(BlockColored.COLOR)
                Blocks.stained_glass -> state.getValue(BlockStainedGlass.COLOR)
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

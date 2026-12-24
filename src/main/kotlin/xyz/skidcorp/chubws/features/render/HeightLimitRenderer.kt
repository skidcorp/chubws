package xyz.skidcorp.chubws.features.render

import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.WorldClient
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.client.renderer.Tessellator
import net.minecraft.client.renderer.WorldRenderer
import net.minecraft.client.renderer.vertex.DefaultVertexFormats
import net.minecraft.init.Blocks
import net.minecraft.util.BlockPos
import org.lwjgl.opengl.GL11
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.event.ClientTickEvents
import xyz.skidcorp.chubws.event.LevelRenderEvents
import xyz.skidcorp.chubws.event.RenderWorldLastEvent
import xyz.skidcorp.chubws.features.hud.BedwarsInfo
import xyz.skidcorp.chubws.game.PikaGameState
import kotlin.math.floor

object HeightLimitRenderer {
    private const val RADIUS = 128

    private const val CHUNK_SHIFT = 4
    private const val CHUNK_BUILD_BUDGET_PER_TICK = 4
    private const val CHUNK_EVICT_BUFFER = 48

    private const val FACE_TOP = 0
    private const val FACE_BOTTOM = 1
    private const val FACE_NORTH = 2
    private const val FACE_SOUTH = 3
    private const val FACE_WEST = 4
    private const val FACE_EAST = 5

    private val EMPTY_FACES = IntArray(0)

    private class ChunkCache(val cx: Int, val cz: Int) {
        var built = false
        var queued = false
        var dirty = false
        var faces: IntArray = EMPTY_FACES
    }

    private val dirtyKeys = ArrayList<Long>()

    private val chunkMap = HashMap<Long, ChunkCache>()
    private val buildQueue = ArrayDeque<Long>()

    private var revalidateKeys: LongArray = LongArray(0)
    private var revalidateIndex = 0
    private var revalidateDirty = true

    private var cachedTargetY: Int = Int.MIN_VALUE

    private var cachedLevel:
    WorldClient? = null

    private var lastPlayerChunkX = Int.MIN_VALUE
    private var lastPlayerChunkZ = Int.MIN_VALUE

    private var wasActive = false

    private fun chunkKey(cx: Int, cz: Int): Long {
        return (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)
    }

    private fun packFace(x: Int, z: Int, width: Int, height: Int, face: Int): Int {
        return x or (z shl 4) or ((width - 1) shl 8) or ((height - 1) shl 12) or (face shl 16)
    }

    private fun unpackX(v: Int): Int {
        return v and 0xF
    }

    private fun unpackZ(v: Int): Int {
        return (v ushr 4) and 0xF
    }

    private fun unpackWidth(v: Int): Int {
        return ((v ushr 8) and 0xF) + 1
    }

    private fun unpackHeight(v: Int): Int {
        return ((v ushr 12) and 0xF) + 1
    }

    private fun unpackFace(v: Int): Int {
        return (v ushr 16) and 0x7
    }

    fun register() {
        LevelRenderEvents.AFTER_TRANSLUCENT_FEATURES.register(::onWorldRender)

        ClientTickEvents.END_CLIENT_TICK.register { onClientTick() }
    }

    private fun clearCache() {
        chunkMap.clear()
        buildQueue.clear()

        cachedTargetY = Int.MIN_VALUE
        cachedLevel = null

        lastPlayerChunkX = Int.MIN_VALUE
        lastPlayerChunkZ = Int.MIN_VALUE

        revalidateKeys = LongArray(0)
        revalidateIndex = 0
        revalidateDirty = true
    }

    private fun onClientTick() {
        if (!ChubwsConfig.debugModeEnabled && (!ChubwsConfig.heightOverlay || !PikaGameState.inBedwars)) {
            if (wasActive) {
                clearCache()
            }

            wasActive = false
            return
        }

        wasActive = true

        val level = cachedLevel ?: return

        if (chunkMap.isEmpty()) {
            return
        }

        val targetY = cachedTargetY

        if (targetY == Int.MIN_VALUE) {
            return
        }

        var budget = CHUNK_BUILD_BUDGET_PER_TICK

        while (budget > 0 && buildQueue.isNotEmpty()) {
            val key = buildQueue.removeFirst()

            val cache = chunkMap[key] ?: continue
            cache.queued = false
            if (cache.built) {
                continue
            }

            buildChunk(cache, level, targetY)
            budget--
        }

        if (budget == CHUNK_BUILD_BUDGET_PER_TICK) {
            revalidateOneChunk(level, targetY)
        }
    }

    private fun revalidateOneChunk(
        level: WorldClient,
        targetY: Int
    ) {
        if (chunkMap.isEmpty()) {
            return
        }

        if (revalidateDirty || revalidateKeys.size != chunkMap.size) {
            revalidateKeys = LongArray(chunkMap.size)

            var index = 0

            for (key in chunkMap.keys) {
                revalidateKeys[index++] = key
            }

            revalidateIndex = 0
            revalidateDirty = false
        }

        if (revalidateKeys.isEmpty()) {
            return
        }

        if (revalidateIndex >= revalidateKeys.size) {
            revalidateIndex = 0
        }

        val key = revalidateKeys[revalidateIndex++]
        val cache = chunkMap[key] ?: return

        if (!cache.built) {
            return
        }

        buildChunk(cache, level, targetY)
    }

    fun onBlockChangedHint(x: Int, y: Int, z: Int) {
        if (chunkMap.isEmpty()) return

        val targetY = cachedTargetY
        if (targetY == Int.MIN_VALUE) return
        if (y < targetY - 1 || y > targetY + 1) return

        val cx = x shr CHUNK_SHIFT
        val cz = z shr CHUNK_SHIFT

        markDirty(cx, cz)

        if (y == targetY) {
            val lx = x and 15
            val lz = z and 15
            if (lx == 0) markDirty(cx - 1, cz)
            if (lx == 15) markDirty(cx + 1, cz)
            if (lz == 0) markDirty(cx, cz - 1)
            if (lz == 15) markDirty(cx, cz + 1)
        }
    }

    private fun markDirty(cx: Int, cz: Int) {
        val key = chunkKey(cx, cz)
        val cache = chunkMap[key] ?: return
        if (!cache.built) return
        if (!cache.dirty) {
            cache.dirty = true
            dirtyKeys.add(key)
        }
    }

    private fun flushDirty(
        level:
        WorldClient,
        targetY: Int
    ) {
        if (dirtyKeys.isEmpty()) return
        for (key in dirtyKeys) {
            val cache = chunkMap[key] ?: continue
            cache.dirty = false
            buildChunk(cache, level, targetY)
        }
        dirtyKeys.clear()
    }

    private fun buildChunk(
        cache: ChunkCache,
        level: WorldClient,
        targetY: Int
    ) {
        val baseX = cache.cx shl CHUNK_SHIFT
        val baseZ = cache.cz shl CHUNK_SHIFT

        val haloAir = BooleanArray(18 * 18)

        val correctBlock = BooleanArray(16 * 16)

        for (dx in -1..16) {
            for (dz in -1..16) {
                val wx = baseX + dx
                val wz = baseZ + dz

                val haloIndex = (dx + 1) * 18 + (dz + 1)

                val pos = BlockPos(wx, targetY, wz)
                val state = level.getBlockState(pos)

                haloAir[haloIndex] = level.isAirBlock(pos)

                if (dx in 0..15 && dz in 0..15) {
                    correctBlock[dx * 16 + dz] = state.block == Blocks.wool
                }
            }
        }

        val blockBits = LongArray(4)

        for (lx in 0 until 16) {
            for (lz in 0 until 16) {
                if (!correctBlock[lx * 16 + lz]) {
                    continue
                }

                val bit = lz * 16 + lx

                blockBits[bit ushr 6] = blockBits[bit ushr 6] or (1L shl (bit and 63))
            }
        }

        if (blockBits[0] == 0L && blockBits[1] == 0L && blockBits[2] == 0L && blockBits[3] == 0L) {
            cache.faces = EMPTY_FACES
            cache.built = true
            return
        }

        val topMask = BooleanArray(16 * 16)
        val bottomMask = BooleanArray(16 * 16)
        val northMask = BooleanArray(16 * 16)
        val southMask = BooleanArray(16 * 16)
        val westMask = BooleanArray(16 * 16)
        val eastMask = BooleanArray(16 * 16)

        fun isCorrect(lx: Int, lz: Int): Boolean {
            val bit = lz * 16 + lx

            return (blockBits[bit ushr 6] and (1L shl (bit and 63))) != 0L
        }

        for (lx in 0 until 16) {
            for (lz in 0 until 16) {
                if (!isCorrect(lx, lz)) {
                    continue
                }

                val index = lx * 16 + lz

                if (haloAir[(lx + 1) * 18 + lz]) {
                    northMask[index] = true
                }

                if (haloAir[(lx + 1) * 18 + (lz + 2)]) {
                    southMask[index] = true
                }

                if (haloAir[lx * 18 + (lz + 1)]) {
                    westMask[index] = true
                }

                if (haloAir[(lx + 2) * 18 + (lz + 1)]) {
                    eastMask[index] = true
                }

                val abovePos = BlockPos(baseX + lx, targetY + 1, baseZ + lz)
                val belowPos = BlockPos(baseX + lx, targetY - 1, baseZ + lz)

                if (level.isAirBlock(abovePos)) {
                    topMask[index] = true
                }

                if (level.isAirBlock(belowPos)) {
                    bottomMask[index] = true
                }
            }
        }

        val result = IntArray(1536)
        var resultCount = 0

        resultCount = greedyMeshHorizontal(
            topMask,
            FACE_TOP,
            result,
            resultCount
        )

        resultCount = greedyMeshHorizontal(
            bottomMask,
            FACE_BOTTOM,
            result,
            resultCount
        )

        resultCount = greedyMeshNorthSouth(
            northMask,
            FACE_NORTH,
            result,
            resultCount
        )

        resultCount = greedyMeshNorthSouth(
            southMask,
            FACE_SOUTH,
            result,
            resultCount
        )

        resultCount = greedyMeshWestEast(
            westMask,
            FACE_WEST,
            result,
            resultCount
        )

        resultCount = greedyMeshWestEast(
            eastMask,
            FACE_EAST,
            result,
            resultCount
        )

        cache.faces =
            if (resultCount == 0) {
                EMPTY_FACES
            } else {
                result.copyOf(resultCount)
            }

        cache.built = true
    }

    private fun greedyMeshHorizontal(mask: BooleanArray, face: Int, result: IntArray, initialCount: Int): Int {
        var resultCount = initialCount

        for (x in 0 until 16) {
            for (z in 0 until 16) {
                val index = x * 16 + z

                if (!mask[index]) {
                    continue
                }

                var width = 1
                while (z + width < 16 && mask[x * 16 + z + width]) {
                    width++
                }

                var height = 1

                outer@ while (x + height < 16) {
                    for (dz in 0 until width) {
                        if (!mask[(x + height) * 16 + z + dz]) {
                            break@outer
                        }
                    }

                    height++
                }

                for (dx in 0 until height) {
                    for (dz in 0 until width) {
                        mask[(x + dx) * 16 + z + dz] = false
                    }
                }

                result[resultCount++] =
                    packFace(
                        x = x,
                        z = z,
                        width = height,
                        height = width,
                        face = face
                    )
            }
        }

        return resultCount
    }

    private fun greedyMeshNorthSouth(mask: BooleanArray, face: Int, result: IntArray, initialCount: Int): Int {
        var resultCount = initialCount

        for (z in 0 until 16) {
            var x = 0

            while (x < 16) {
                if (!mask[x * 16 + z]) {
                    x++
                    continue
                }

                val startX = x
                while (x < 16 && mask[x * 16 + z]) {
                    x++
                }

                val width = x - startX
                for (mergedX in startX until x) {
                    mask[mergedX * 16 + z] = false
                }

                result[resultCount++] =
                    packFace(
                        x = startX,
                        z = z,
                        width = width,
                        height = 1,
                        face = face
                    )
            }
        }

        return resultCount
    }

    private fun greedyMeshWestEast(mask: BooleanArray, face: Int, result: IntArray, initialCount: Int): Int {
        var resultCount = initialCount

        for (x in 0 until 16) {
            var z = 0

            while (z < 16) {
                if (!mask[x * 16 + z]) {
                    z++
                    continue
                }

                val startZ = z
                while (z < 16 && mask[x * 16 + z]) {
                    z++
                }

                val width = z - startZ
                for (mergedZ in startZ until z) {
                    mask[x * 16 + mergedZ] = false
                }

                result[resultCount++] =
                    packFace(
                        x = x,
                        z = startZ,
                        width = width,
                        height = 1,
                        face = face
                    )
            }
        }

        return resultCount
    }

    private fun onWorldRender(
        event: RenderWorldLastEvent
    ) {
        if (!ChubwsConfig.debugModeEnabled && (!ChubwsConfig.heightOverlay || !PikaGameState.inBedwars)) {
            return
        }

        val mc =
        Minecraft.getMinecraft()

        val player =
        mc.thePlayer
                ?: return

        val level =
        mc.theWorld
                ?: return

        val targetY = (BedwarsInfo.maxBuildY() ?: return) - 1

        val partialTicks = event.partialTicks

        val viewerX =
                player.lastTickPosX +
                    (player.posX - player.lastTickPosX) * partialTicks

        val viewerY =
                player.lastTickPosY +
                    (player.posY - player.lastTickPosY) * partialTicks

        val viewerZ =
                player.lastTickPosZ +
                    (player.posZ - player.lastTickPosZ) * partialTicks

        val playerX =
        floor(player.posX).toInt()

        val playerZ =
        floor(player.posZ).toInt()

        syncCacheRegion(
            targetY,
            level,
            playerX,
            playerZ
        )

        flushDirty(level, targetY)

        val tessellator = Tessellator.getInstance()
        val buffer = tessellator.worldRenderer

        GlStateManager.pushMatrix()

        buffer.setTranslation(0.0, 0.0, 0.0)

        GlStateManager.enableBlend()

        GlStateManager.tryBlendFuncSeparate(
            GL11.GL_SRC_ALPHA,
            GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_ONE,
            GL11.GL_ZERO
        )

        GlStateManager.disableTexture2D()
        GlStateManager.disableCull()

        GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL)
        GL11.glPolygonOffset(-1.0f, -1.0f)

        buffer.begin(
            GL11.GL_QUADS,
            DefaultVertexFormats.POSITION_COLOR
        )

        renderCachedOverlay(
            buffer,
            playerX,
            playerZ,
            viewerX,
            viewerY,
            viewerZ
        )

        tessellator.draw()

        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL)

        buffer.setTranslation(0.0, 0.0, 0.0)

        GlStateManager.enableCull()
        GlStateManager.enableTexture2D()
        GlStateManager.disableBlend()

        GlStateManager.popMatrix()
    }

    private fun syncCacheRegion(
        targetY: Int,
        level: WorldClient,
        playerX: Int,
        playerZ: Int
    ) {
        val levelChanged = cachedLevel !== level
        val yChanged = cachedTargetY != targetY

        if (levelChanged || yChanged) {
            chunkMap.clear()
            buildQueue.clear()

            cachedLevel = level
            cachedTargetY = targetY

            lastPlayerChunkX = Int.MIN_VALUE
            lastPlayerChunkZ = Int.MIN_VALUE

            revalidateKeys = LongArray(0)
            revalidateIndex = 0
            revalidateDirty = true
        }

        val playerChunkX = playerX shr CHUNK_SHIFT
        val playerChunkZ = playerZ shr CHUNK_SHIFT

        if (playerChunkX == lastPlayerChunkX && playerChunkZ == lastPlayerChunkZ) {
            return
        }

        lastPlayerChunkX = playerChunkX
        lastPlayerChunkZ = playerChunkZ

        val minCx = (playerX - RADIUS) shr CHUNK_SHIFT
        val maxCx = (playerX + RADIUS) shr CHUNK_SHIFT
        val minCz = (playerZ - RADIUS) shr CHUNK_SHIFT
        val maxCz = (playerZ + RADIUS) shr CHUNK_SHIFT

        for (cx in minCx..maxCx) {
            for (cz in minCz..maxCz) {
                val key = chunkKey(cx, cz)

                if (chunkMap.containsKey(key)) {
                    continue
                }

                chunkMap[key] = ChunkCache(cx, cz)
                buildQueue.addLast(key)
                chunkMap[key]?.queued = true
            }
        }

        val bufferChunks = CHUNK_EVICT_BUFFER shr CHUNK_SHIFT

        val evictMinCx = minCx - bufferChunks - 1
        val evictMaxCx = maxCx + bufferChunks + 1
        val evictMinCz = minCz - bufferChunks - 1
        val evictMaxCz = maxCz + bufferChunks + 1

        val iterator = chunkMap.entries.iterator()

        var removedAny = false

        while (iterator.hasNext()) {
            val cache = iterator.next().value

            if (cache.cx !in evictMinCx..evictMaxCx || cache.cz < evictMinCz || cache.cz > evictMaxCz) {
                iterator.remove()
                removedAny = true
            }
        }

        revalidateDirty = if (removedAny) {
            true
        } else {
            true
        }
    }

    private fun renderCachedOverlay(
        buffer:
        WorldRenderer,
        playerX: Int,
        playerZ: Int,
        viewerX: Double,
        viewerY: Double,
        viewerZ: Double
    ) {
        val targetY = cachedTargetY

        if (targetY == Int.MIN_VALUE || chunkMap.isEmpty()) {
            return
        }

        val alpha = ChubwsConfig.heightOverlayOpacity.toFloat() / 100f

        val minX = playerX - RADIUS
        val maxX = playerX + RADIUS

        val minZ = playerZ - RADIUS
        val maxZ = playerZ + RADIUS

        for (cache in chunkMap.values) {
            if (!cache.built || cache.faces.isEmpty()) {
                continue
            }

            val baseX = cache.cx shl CHUNK_SHIFT
            val baseZ = cache.cz shl CHUNK_SHIFT

            if (baseX + 15 < minX || baseX > maxX || baseZ + 15 < minZ || baseZ > maxZ) {
                continue
            }

            for (packed in cache.faces) {
                val face = unpackFace(packed)

                val localX = unpackX(packed)
                val localZ = unpackZ(packed)

                val extentA = unpackWidth(packed)
                val extentB = unpackHeight(packed)

                val wx = baseX + localX
                val wz = baseZ + localZ

                if (face == FACE_TOP || face == FACE_BOTTOM) {
                    val xEnd = wx + extentA
                    val zEnd = wz + extentB

                    if (xEnd <= minX || wx > maxX || zEnd <= minZ || wz > maxZ) {
                        continue
                    }

                    val x0 = (wx - viewerX).toFloat()
                    val x1 = (xEnd - viewerX).toFloat()
                    val z0 = (wz - viewerZ).toFloat()
                    val z1 = (zEnd - viewerZ).toFloat()

                    val y = if (face == FACE_TOP) {
                        (targetY + 1.0 - viewerY).toFloat()
                    } else {
                        (targetY - viewerY).toFloat()
                    }

                    if (face == FACE_TOP) {
                        drawTop(
                            buffer,
                            x0,
                            y,
                            z0,
                            x1,
                            z1,
                            alpha
                        )
                    } else {
                        drawBottom(
                            buffer,
                            x0,
                            y,
                            z0,
                            x1,
                            z1,
                            alpha
                        )
                    }

                    continue
                }

                if (face == FACE_NORTH || face == FACE_SOUTH) {
                    val xEnd = wx + extentA

                    if (xEnd <= minX || wx > maxX || wz < minZ || wz > maxZ) {
                        continue
                    }

                    val x0 = (wx - viewerX).toFloat()
                    val x1 = (xEnd - viewerX).toFloat()
                    val y0 = (targetY - viewerY).toFloat()
                    val y1 = (targetY + 1.0 - viewerY).toFloat()

                    val z = if (face == FACE_NORTH) {
                        (wz - viewerZ).toFloat()
                    } else {
                        (wz + 1.0 - viewerZ).toFloat()
                    }

                    if (face == FACE_NORTH) {
                        drawNorth(
                            buffer,
                            x0,
                            x1,
                            y0,
                            y1,
                            z,
                            alpha
                        )
                    } else {
                        drawSouth(
                            buffer,
                            x0,
                            x1,
                            y0,
                            y1,
                            z,
                            alpha
                        )
                    }

                    continue
                }

                if (face == FACE_WEST || face == FACE_EAST) {
                    val zEnd = wz + extentA

                    if (wx !in minX..maxX || zEnd <= minZ || wz > maxZ) {
                        continue
                    }

                    val y0 = (targetY - viewerY).toFloat()
                    val y1 = (targetY + 1.0 - viewerY).toFloat()
                    val z0 = (wz - viewerZ).toFloat()
                    val z1 = (zEnd - viewerZ).toFloat()

                    val x = if (face == FACE_WEST) {
                        (wx - viewerX).toFloat()
                    } else {
                        (wx + 1.0 - viewerX).toFloat()
                    }

                    if (face == FACE_WEST) {
                        drawWest(
                            buffer,
                            x,
                            y0,
                            y1,
                            z0,
                            z1,
                            alpha
                        )
                    } else {
                        drawEast(
                            buffer,
                            x,
                            y0,
                            y1,
                            z0,
                            z1,
                            alpha
                        )
                    }
                }
            }
        }
    }

    private fun drawTop(
        buffer: WorldRenderer,
        x0: Float,
        y: Float,
        z0: Float,
        x1: Float,
        z1: Float,
        alpha: Float
    ) {
        vertex(
            buffer,
            x0,
            y,
            z0,
            alpha
        )

        vertex(
            buffer,
            x0,
            y,
            z1,
            alpha
        )

        vertex(
            buffer,
            x1,
            y,
            z1,
            alpha
        )

        vertex(
            buffer,
            x1,
            y,
            z0,
            alpha
        )
    }

    private fun drawBottom(
        buffer: WorldRenderer,
        x0: Float,
        y: Float,
        z0: Float,
        x1: Float,
        z1: Float,
        alpha: Float
    ) {
        vertex(
            buffer,
            x0,
            y,
            z0,
            alpha
        )

        vertex(
            buffer,
            x1,
            y,
            z0,
            alpha
        )

        vertex(
            buffer,
            x1,
            y,
            z1,
            alpha
        )

        vertex(
            buffer,
            x0,
            y,
            z1,
            alpha
        )
    }

    private fun drawNorth(
        buffer: WorldRenderer,
        x0: Float,
        x1: Float,
        y0: Float,
        y1: Float,
        z: Float,
        alpha: Float
    ) {
        vertex(
            buffer,
            x0,
            y0,
            z,
            alpha
        )

        vertex(
            buffer,
            x0,
            y1,
            z,
            alpha
        )

        vertex(
            buffer,
            x1,
            y1,
            z,
            alpha
        )

        vertex(
            buffer,
            x1,
            y0,
            z,
            alpha
        )
    }

    private fun drawSouth(
        buffer: WorldRenderer,
        x0: Float,
        x1: Float,
        y0: Float,
        y1: Float,
        z: Float,
        alpha: Float
    ) {
        vertex(
            buffer,
            x1,
            y0,
            z,
            alpha
        )

        vertex(
            buffer,
            x1,
            y1,
            z,
            alpha
        )

        vertex(
            buffer,
            x0,
            y1,
            z,
            alpha
        )

        vertex(
            buffer,
            x0,
            y0,
            z,
            alpha
        )
    }

    private fun drawWest(
        buffer: WorldRenderer,
        x: Float,
        y0: Float,
        y1: Float,
        z0: Float,
        z1: Float,
        alpha: Float
    ) {
        vertex(
            buffer,
            x,
            y0,
            z1,
            alpha
        )

        vertex(
            buffer,
            x,
            y1,
            z1,
            alpha
        )

        vertex(
            buffer,
            x,
            y1,
            z0,
            alpha
        )

        vertex(
            buffer,
            x,
            y0,
            z0,
            alpha
        )
    }

    private fun drawEast(
        buffer: WorldRenderer,
        x: Float,
        y0: Float,
        y1: Float,
        z0: Float,
        z1: Float,
        alpha: Float
    ) {
        vertex(
            buffer,
            x,
            y0,
            z0,
            alpha
        )

        vertex(
            buffer,
            x,
            y1,
            z0,
            alpha
        )

        vertex(
            buffer,
            x,
            y1,
            z1,
            alpha
        )

        vertex(
            buffer,
            x,
            y0,
            z1,
            alpha
        )
    }

    private fun vertex(
        buffer: WorldRenderer,
        x: Float,
        y: Float,
        z: Float,
        alpha: Float
    ) {
        buffer
            .pos(
                x.toDouble(),
                y.toDouble(),
                z.toDouble()
            )
            .color(
                0f,
                0f,
                0f,
                alpha
            )
            .endVertex()
    }
}

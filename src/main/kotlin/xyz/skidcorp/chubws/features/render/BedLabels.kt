package xyz.skidcorp.chubws.features.render

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.util.Vec3
import org.lwjgl.opengl.GL11
import xyz.skidcorp.chubws.config.ChubwsConfig
import xyz.skidcorp.chubws.event.LevelRenderEvents
import xyz.skidcorp.chubws.event.RenderWorldLastEvent
import xyz.skidcorp.chubws.game.PikaGameState
import xyz.skidcorp.chubws.game.TeamColor

/** Floats the team's name above its bed. Hidden behind blocks like anything else in the world. */
object BedLabels {
    private const val SCALE = 0.02
    private const val HEIGHT = 1.1
    /** Labels keep their apparent size from this distance on, so they stay readable. */
    private const val FULL_SIZE_DISTANCE = 10.0
    private const val BACKGROUND = 0x60000000

    fun register() {
        LevelRenderEvents.AFTER_TRANSLUCENT_FEATURES.register(::onWorldRender)
    }

    private fun onWorldRender(event: RenderWorldLastEvent) {
        if (!ChubwsConfig.bedLabels || !PikaGameState.inGame) return
        val mc = Minecraft.getMinecraft()
        val view = mc.renderViewEntity ?: return
        val partialTicks = event.partialTicks
        val camera = Vec3(
            view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks,
            view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks,
            view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks
        )
        for ((bed, team) in ColoredBeds.bedCenters) draw(mc, bed.subtract(camera), team)
    }

    /** [offset] is where the bed is from the camera's feet. */
    private fun draw(mc: Minecraft, offset: Vec3, team: TeamColor) {
        val font = mc.fontRendererObj
        val text = "§${team.code}§l" + team.name.lowercase().replaceFirstChar { it.uppercase() }
        val halfWidth = font.getStringWidth(text) / 2
        val scale = SCALE * maxOf(1.0, offset.lengthVector() / FULL_SIZE_DISTANCE)

        GlStateManager.pushMatrix()
        GlStateManager.translate(offset.xCoord, offset.yCoord + HEIGHT, offset.zCoord)
        GlStateManager.rotate(-mc.renderManager.playerViewY, 0f, 1f, 0f)
        GlStateManager.rotate(mc.renderManager.playerViewX, 1f, 0f, 0f)
        GlStateManager.scale(-scale, -scale, scale)
        GlStateManager.disableLighting()
        GlStateManager.disableCull()

        Gui.drawRect(-halfWidth - 2, -2, halfWidth + 2, font.FONT_HEIGHT, BACKGROUND)
        GlStateManager.enableBlend()
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO)
        font.drawString(text, -halfWidth, 0, -1)

        GlStateManager.color(1f, 1f, 1f, 1f)
        GlStateManager.enableCull()
        GlStateManager.popMatrix()
    }
}

package xyz.skidcorp.chubws.mixins;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BlockModelShapes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xyz.skidcorp.chubws.features.render.ColoredBeds;

@Mixin(BlockModelShapes.class)
abstract class BlockModelShapesMixin {
    @Inject(method = "getTexture", at = @At("HEAD"), cancellable = true)
    private void chubws$coloredBedParticles(IBlockState state, CallbackInfoReturnable<TextureAtlasSprite> cir) {
        TextureAtlasSprite sprite = ColoredBeds.getParticleTexture(state);
        if (sprite != null) {
            cir.setReturnValue(sprite);
        }
    }

    @Inject(method = "reloadModels", at = @At("HEAD"))
    private void chubws$reloadModels(CallbackInfo ci) {
        ColoredBeds.reloadModels();
    }
}

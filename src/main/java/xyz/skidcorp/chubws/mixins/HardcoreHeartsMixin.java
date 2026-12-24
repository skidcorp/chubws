package xyz.skidcorp.chubws.mixins;

import net.minecraft.world.storage.WorldInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xyz.skidcorp.chubws.features.render.HardcoreHearts;

@Mixin(
        WorldInfo.class
)
abstract class HardcoreHeartsMixin {
    @Inject(
            method =
                    "isHardcoreModeEnabled",
            at = @At("RETURN"),
            cancellable = true
    )
    private void chubws$forceHardcore(CallbackInfoReturnable<Boolean> cir) {
        if (HardcoreHearts.INSTANCE.shouldForce()) {
            cir.setReturnValue(true);
        }
    }
}

package xyz.skidcorp.chubws.mixins;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.skidcorp.chubws.features.notifications.MiningFatigueNotifier;

@Mixin(
        EntityLivingBase.class
)
abstract class LivingEntityMixin {
    @Inject(method = "addPotionEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;onNewPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"))
    private void chubws$onEffectAdded(PotionEffect effect, CallbackInfo ci) {
        MiningFatigueNotifier.INSTANCE.onEffectAdded(this, effect.getPotionID() == Potion.digSlowdown.getId());
    }
}

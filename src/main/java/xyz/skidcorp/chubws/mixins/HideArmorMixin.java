package xyz.skidcorp.chubws.mixins;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import xyz.skidcorp.chubws.features.render.HideArmor;

import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
    LayerArmorBase.class
)
abstract class HideArmorMixin {
    
    @Shadow
    public abstract ItemStack getCurrentArmor(EntityLivingBase entityLivingBaseIn, int armorSlot);

    @Inject(method = "renderLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/LayerArmorBase;getArmorModel(I)Lnet/minecraft/client/model/ModelBase;"), cancellable = true)
    private void chubws$cancelArmor(EntityLivingBase entityLivingBaseIn, float f, float g, float partialTicks, float h, float i, float j, float scale, int armorSlot, CallbackInfo ci) {
        if (!entityLivingBaseIn.isInvisible() && HideArmor.shouldHideArmor(getCurrentArmor(entityLivingBaseIn, armorSlot))) {
            ci.cancel();
        }
    }
}

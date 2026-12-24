package xyz.skidcorp.chubws.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.skidcorp.chubws.features.shop.BedwarsShop;

@Mixin(GuiContainer.class)
abstract class MiddleClickGUIItemsMixin {
    private static final int PICKUP = 0;
    private static final int QUICK_MOVE = 1;
    private static final int CLONE = 3;
    private static final int PICKUP_ALL = 6;

    @WrapOperation(
            method = "mouseClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/inventory/GuiContainer;handleMouseClick(Lnet/minecraft/inventory/Slot;III)V")
    )
    private void chubws$useMiddleClick(GuiContainer instance, Slot slot, int slotId, int button, int mode, Operation<Void> original) {
        if (button == 0 && mode == PICKUP && BedwarsShop.usesMiddleClick(instance, slot)) {
            original.call(instance, slot, slotId, 2, CLONE);
        } else {
            original.call(instance, slot, slotId, button, mode);
        }
    }

    // Releasing a double click sends extra clicks, which could buy once more
    @WrapOperation(
            method = "mouseReleased",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/inventory/GuiContainer;handleMouseClick(Lnet/minecraft/inventory/Slot;III)V")
    )
    private void chubws$dropDoubleClick(GuiContainer instance, Slot slot, int slotId, int button, int mode, Operation<Void> original) {
        if ((mode == PICKUP_ALL || mode == QUICK_MOVE) && BedwarsShop.usesMiddleClick(instance, slot)) return;
        original.call(instance, slot, slotId, button, mode);
    }
}

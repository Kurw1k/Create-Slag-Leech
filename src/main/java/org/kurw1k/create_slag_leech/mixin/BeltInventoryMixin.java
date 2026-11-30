package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import net.minecraft.core.Direction;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BeltInventory.class, remap = false)
abstract class BeltInventoryMixin {
    @Shadow @Final private BeltBlockEntity belt;

    // Let Create flush queued changes before taking its normal stopped-belt path.
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;getSpeed()F"))
    private float slagLeech$transportSpeed(BeltBlockEntity belt) {
        return BeltJamBehaviour.isJammed(belt) ? 0 : belt.getSpeed();
    }

    @Inject(method = "canInsertAtFromSide", at = @At("HEAD"), cancellable = true)
    private void slagLeech$rejectInventoryInsertion(int segment, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (BeltJamBehaviour.isJammed(belt)) cir.setReturnValue(false);
    }
}

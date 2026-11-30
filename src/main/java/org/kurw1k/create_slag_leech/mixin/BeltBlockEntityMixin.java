package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = BeltBlockEntity.class, remap = false)
abstract class BeltBlockEntityMixin {
    @Inject(method = "addBehaviours", at = @At("TAIL"))
    private void slagLeech$addJamBehaviour(List<BlockEntityBehaviour> behaviours, CallbackInfo ci) {
        behaviours.add(new BeltJamBehaviour((BeltBlockEntity) (Object) this));
    }

    // These queries govern transport and insertion, not the kinetic network or the pulleys.
    @Redirect(method = {"tick", "getBeltMovementSpeed", "canInsertFrom", "isOccupied"},
            at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;getSpeed()F"),
            require = 4)
    private float slagLeech$transportSpeed(BeltBlockEntity belt) {
        return BeltJamBehaviour.isJammed(belt) ? 0 : belt.getSpeed();
    }

    @Inject(method = "tryInsertingFromSide", at = @At("HEAD"), cancellable = true)
    private void slagLeech$rejectDirectInsertion(TransportedItemStack item, Direction side, boolean simulate,
                                                CallbackInfoReturnable<ItemStack> cir) {
        // Brass tunnel insertion can bypass the usual occupied check.
        if (BeltJamBehaviour.isJammed((BeltBlockEntity) (Object) this)) cir.setReturnValue(item.stack);
    }
}

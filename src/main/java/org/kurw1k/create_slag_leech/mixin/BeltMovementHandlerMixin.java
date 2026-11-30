package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.BeltMovementHandler;
import net.minecraft.world.entity.Entity;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BeltMovementHandler.class, remap = false)
abstract class BeltMovementHandlerMixin {
    @Inject(method = "transportEntity", at = @At("HEAD"), cancellable = true)
    private static void slagLeech$carryOnlyDuringChase(BeltBlockEntity controller, Entity entity,
                                                      BeltMovementHandler.TransportedEntityInfo contact, CallbackInfo ci) {
        if (entity instanceof SlagLeechEntity leech
                && (contact.getTicksSinceLastCollision() != 1 || !leech.rideBeltWhileChasing(controller))) {
            ci.cancel();
        }
    }

    @Inject(method = "transportEntity", at = @At("RETURN"))
    private static void slagLeech$checkRideProgress(BeltBlockEntity controller, Entity entity,
                                                   BeltMovementHandler.TransportedEntityInfo contact, CallbackInfo ci) {
        if (entity instanceof SlagLeechEntity leech) leech.finishBeltRide();
    }
}

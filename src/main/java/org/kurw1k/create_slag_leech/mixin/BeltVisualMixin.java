package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltVisual;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = BeltVisual.class, remap = false)
abstract class BeltVisualMixin {
    @Redirect(method = "setup", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;getSpeed()F"))
    private float slagLeech$scrollSpeed(BeltBlockEntity belt) {
        return BeltJamBehaviour.isJammed(belt) ? 0 : belt.getSpeed();
    }
}

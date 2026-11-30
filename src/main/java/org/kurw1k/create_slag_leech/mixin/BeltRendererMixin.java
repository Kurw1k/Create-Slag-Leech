package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltRenderer;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = BeltRenderer.class, remap = false)
abstract class BeltRendererMixin {
    @Redirect(method = {"renderSafe", "renderItem"}, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;getSpeed()F"), require = 2)
    private float slagLeech$scrollAndInterpolationSpeed(BeltBlockEntity belt) {
        return BeltJamBehaviour.isJammed(belt) ? 0 : belt.getSpeed();
    }
}

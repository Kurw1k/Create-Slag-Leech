package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import dev.engine_room.flywheel.lib.visualization.VisualizationHelper;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BeltBlockEntity.class, remap = false)
abstract class BeltVisualRefreshMixin {
    @Unique private boolean slagLeech$wasJammed;

    @Inject(method = "tick", at = @At("HEAD"))
    private void slagLeech$refreshVisualOnJamChange(CallbackInfo ci) {
        BeltBlockEntity belt = (BeltBlockEntity) (Object) this;
        if (!belt.hasLevel() || !belt.getLevel().isClientSide) return;
        // Each loaded segment tracks the controller's state, including segments loaded mid-jam.
        boolean jammed = BeltJamBehaviour.isJammed(belt);
        if (jammed == slagLeech$wasJammed) return;
        slagLeech$wasJammed = jammed;
        VisualizationHelper.queueUpdate(belt);
    }
}

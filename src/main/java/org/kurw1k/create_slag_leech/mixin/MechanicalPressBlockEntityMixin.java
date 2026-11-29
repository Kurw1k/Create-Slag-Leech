package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.press.PressingBehaviour;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import org.kurw1k.create_slag_leech.base.BasinTrapBehaviour;
import org.kurw1k.create_slag_leech.base.TrapPress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = MechanicalPressBlockEntity.class, remap = false)
abstract class MechanicalPressBlockEntityMixin implements TrapPress {
    @Unique private static final String slagLeech$strokeKey = "SlagLeechTrapStroke";
    @Unique private UUID slagLeech$stroke;

    @Override
    public UUID slagLeech$getStroke() {
        return slagLeech$stroke;
    }

    @Override
    public void slagLeech$startStroke(UUID stroke) {
        MechanicalPressBlockEntity press = slagLeech$press();
        slagLeech$stroke = stroke;
        press.getPressingBehaviour().start(PressingBehaviour.Mode.BASIN);
        press.setChanged();
    }

    @Override
    public void slagLeech$abortStroke() {
        if (slagLeech$stroke == null) return;
        MechanicalPressBlockEntity press = slagLeech$press();
        PressingBehaviour motion = press.getPressingBehaviour();
        motion.running = false;
        motion.runningTicks = 0;
        motion.prevRunningTicks = 0;
        motion.particleItems.clear();
        slagLeech$clearStroke();
        press.sendData();
    }

    @Inject(method = "tryProcessInBasin", at = @At("HEAD"), cancellable = true)
    private void slagLeech$processCaptive(boolean simulate, CallbackInfoReturnable<Boolean> cir) {
        if (slagLeech$stroke == null) return;
        BasinTrapBehaviour trap = slagLeech$findTrap();
        boolean valid = trap != null && trap.ownsStroke(slagLeech$stroke);
        if (valid && !simulate) trap.compress(slagLeech$stroke);
        // Не выполняем сохранённый обычный рецепт во время хода ловушки.
        cir.setReturnValue(valid);
    }

    @Inject(method = "onPressingCompleted", at = @At("HEAD"), cancellable = true)
    private void slagLeech$finishCaptive(CallbackInfo ci) {
        if (slagLeech$stroke == null) return;
        BasinTrapBehaviour trap = slagLeech$findTrap();
        if (trap != null) trap.finish(slagLeech$stroke);
        slagLeech$clearStroke();
        ci.cancel();
    }

    @Inject(method = "onBasinRemoved", at = @At("TAIL"))
    private void slagLeech$basinRemoved(CallbackInfo ci) {
        if (slagLeech$stroke != null) slagLeech$clearStroke();
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void slagLeech$writeStroke(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (!clientPacket && slagLeech$stroke != null) tag.putUUID(slagLeech$strokeKey, slagLeech$stroke);
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void slagLeech$readStroke(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (!clientPacket) slagLeech$stroke = tag.hasUUID(slagLeech$strokeKey) ? tag.getUUID(slagLeech$strokeKey) : null;
    }

    @Unique
    private void slagLeech$clearStroke() {
        MechanicalPressBlockEntity press = slagLeech$press();
        slagLeech$stroke = null;
        press.setChanged();
        press.basinChecker.scheduleUpdate();
    }

    @Unique
    private BasinTrapBehaviour slagLeech$findTrap() {
        MechanicalPressBlockEntity press = slagLeech$press();
        return press.getLevel() instanceof ServerLevel level
                ? BasinTrapBehaviour.get(level.getBlockEntity(press.getBlockPos().below(2))) : null;
    }

    @Unique
    private MechanicalPressBlockEntity slagLeech$press() {
        return (MechanicalPressBlockEntity) (Object) this;
    }
}

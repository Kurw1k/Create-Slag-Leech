package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.kurw1k.create_slag_leech.base.BasinTrapBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BasinBlock.class, remap = false)
abstract class BasinBlockMixin {
    @Inject(method = "updateEntityAfterFallOn", at = @At("HEAD"), cancellable = true)
    private void slagLeech$keepPayoutOutside(BlockGetter world, Entity entity, CallbackInfo ci) {
        if ((Object) this != AllBlocks.BASIN.get() || !(world instanceof Level level)
                || !(entity instanceof ItemEntity item) || !item.isAlive()) return;
        if (!level.isClientSide) {
            BlockPos landed = item.getOnPosLegacy();
            if (!AllBlocks.BASIN.has(level.getBlockState(landed))) landed = item.blockPosition();
            if (!BasinTrapBehaviour.isTrapPayout(item, landed)) return;
        }
        // На клиенте не меняем предмет: метка добычи есть только на сервере.
        item.setDeltaMovement(item.getDeltaMovement().multiply(1, 0, 1));
        ci.cancel();
    }
}

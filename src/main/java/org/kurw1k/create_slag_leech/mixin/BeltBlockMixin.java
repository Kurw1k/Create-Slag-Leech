package org.kurw1k.create_slag_leech.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BeltBlock.class, remap = false)
abstract class BeltBlockMixin {
    @Inject(method = "onRemove", at = @At("HEAD"))
    private void slagLeech$releaseBeforeBeltDisassembly(BlockState state, Level level, BlockPos pos,
                                                        BlockState replacement, boolean moving, CallbackInfo ci) {
        // Create removes neighboring block entities before replacing their blocks.
        if (level instanceof ServerLevel && !moving && !replacement.is(state.getBlock())
                && level.getBlockEntity(pos) instanceof BeltBlockEntity segment) {
            BeltJamBehaviour.onBeltRemoved(segment);
        }
    }
}

package org.kurw1k.create_slag_leech.event;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.decoration.encasing.EncasableBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.index.ModBlocks;
import org.kurw1k.create_slag_leech.index.ModItems;

@EventBusSubscriber(modid = CreateSlagLeech.MOD_ID)
public class EncasedShaftInteraction {

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack heldItem = event.getItemStack();
        Player player = event.getEntity();
        if (!heldItem.is(ModItems.SLAG_CASING_ITEM.get()) || player.isSpectator() || !player.mayBuild()
                || player.isShiftKeyDown() || event.getUseBlock().isFalse() || event.getUseItem().isFalse()) {
            return;
        }

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState original = level.getBlockState(pos);
        if (!level.mayInteract(player, pos)) {
            return;
        }

        BlockState encased;
        if (AllBlocks.SHAFT.has(original)) {
            encased = ModBlocks.SLAG_ENCASED_SHAFT.get().defaultBlockState()
                    .setValue(RotatedPillarKineticBlock.AXIS, original.getValue(RotatedPillarKineticBlock.AXIS))
                    .setValue(BlockStateProperties.WATERLOGGED, original.getValue(BlockStateProperties.WATERLOGGED));
        } else if (AllBlocks.COGWHEEL.has(original)) {
            encased = ModBlocks.SLAG_ENCASED_COGWHEEL.get().stateForEncasing(original, level, pos);
        } else if (AllBlocks.LARGE_COGWHEEL.has(original)) {
            encased = ModBlocks.SLAG_ENCASED_LARGE_COGWHEEL.get().stateForEncasing(original, level, pos);
        } else {
            return;
        }

        event.setCanceled(true);
        if (!level.isClientSide) {
            KineticBlockEntity.switchToBlockState(level, pos, encased);
            if (level.getBlockState(pos) != encased) {
                event.setCancellationResult(InteractionResult.FAIL);
                return;
            }
            if (!player.isCreative()) {
                heldItem.shrink(1);
            }
            if (AllBlocks.SHAFT.has(original)) {
                level.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 1.0f, 1.0f);
            } else if (original.getBlock() instanceof EncasableBlock cog) {
                cog.playEncaseSound(level, pos);
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
}

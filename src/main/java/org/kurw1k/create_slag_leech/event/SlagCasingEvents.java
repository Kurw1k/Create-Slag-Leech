package org.kurw1k.create_slag_leech.event;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.index.ModBlocks;
import org.kurw1k.create_slag_leech.index.ModItems;

@EventBusSubscriber(modid = CreateSlagLeech.MOD_ID)
public class SlagCasingEvents {

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack heldItem = event.getItemStack();
        Player player = event.getEntity();
        if (!heldItem.is(ModItems.SLAG_INGOT.get()) || player.isSpectator() || !player.mayBuild()
                || event.getUseBlock().isFalse() || event.getUseItem().isFalse()) {
            return;
        }

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!level.getBlockState(pos).is(Tags.Blocks.STRIPPED_LOGS) || !level.mayInteract(player, pos)) {
            return;
        }

        event.setCanceled(true);
        if (!level.isClientSide) {
            if (!level.setBlockAndUpdate(pos, ModBlocks.SLAG_CASING.get().defaultBlockState())) {
                event.setCancellationResult(InteractionResult.FAIL);
                return;
            }
            if (!player.isCreative()) {
                heldItem.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0f, 1.0f);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
}

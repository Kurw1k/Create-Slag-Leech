package org.kurw1k.create_slag_leech.event;

import com.simibubi.create.AllItems;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;

@EventBusSubscriber(modid = CreateSlagLeech.MOD_ID)
public class BeltJamEvents {
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        var level = event.getLevel();
        var pos = event.getPos();
        if (!event.getItemStack().is(AllItems.WRENCH.get()) || player.isShiftKeyDown() || player.isSpectator()
                || !player.mayBuild() || event.getUseBlock().isFalse() || event.getUseItem().isFalse()
                || !level.mayInteract(player, pos) || !BeltJamBehaviour.tryRepair(player, pos)) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
}

package org.kurw1k.create_slag_leech.base;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.press.PressingBehaviour;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;
import org.kurw1k.create_slag_leech.entity.SoundEvents;
import org.kurw1k.create_slag_leech.index.ModBlockEntityTypes;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;
import org.kurw1k.create_slag_leech.index.ModItems;

import java.util.List;

public class CompressionCupBlockEntity extends BasinBlockEntity implements SlagLeechTrap {
    public static final int CAPTURE_TICKS = 5 * 60 * 20;
    private static final int PRESS_GRACE_TICKS = PressingBehaviour.CYCLE + 20;
    private static final String BAIT_HANDLED_TAG = "create_slag_leech.bait_handled";

    private ItemStack bait = ItemStack.EMPTY;
    private CompoundTag captive;
    private long deadline;
    private boolean startedInTime;
    private boolean compacted;

    public CompressionCupBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.COMPRESSION_CUP.get(), pos, state);
    }

    public static void registerCupCapabilities(RegisterCapabilitiesEvent event) {
        // Create запрашивает инвентарь для рецепта без стороны. Воронки и трубы чашу не опустошают.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntityTypes.COMPRESSION_CUP.get(),
                (cup, side) -> side == null ? cup.itemCapability : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntityTypes.COMPRESSION_CUP.get(),
                (cup, side) -> side == null ? cup.fluidCapability : null);
    }

    public boolean canLure() {
        return captive == null && !bait.isEmpty();
    }

    public boolean capture(SlagLeechEntity leech) {
        if (!(level instanceof ServerLevel server) || leech.level() != server || !canLure() || !leech.isAlive()
                || leech.distanceToSqr(Vec3.atBottomCenterOf(worldPosition)) > 2.56D) return false;

        captive = leech.saveWithoutId(new CompoundTag());
        deadline = server.getGameTime() + CAPTURE_TICKS;
        leech.discard();
        armRecipe();
        updateCupState(server);
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) return;
        if (captive == null) {
            if (bait.isEmpty()) takeBait(server);
        } else {
            tickPress(server);
        }
    }

    private void takeBait(ServerLevel server) {
        AABB opening = new AABB(0.19D, 0.0D, 0.19D, 0.81D, 0.8D, 0.81D).move(worldPosition);
        for (ItemEntity item : server.getEntitiesOfClass(ItemEntity.class, opening, entity -> entity.onGround()
                && !entity.getTags().contains(BAIT_HANDLED_TAG) && entity.getItem().is(AllItems.BRASS_INGOT.get()))) {
            if (!opening.contains(item.position())) continue;
            ItemStack remainder = item.getItem().copy();
            bait = remainder.split(1);
            if (remainder.isEmpty()) {
                item.discard();
            } else {
                item.setItem(remainder);
                item.addTag(BAIT_HANDLED_TAG);
            }
            updateCupState(server);
            return;
        }
    }

    private PressingBehaviour pressAbove() {
        return level.getBlockEntity(worldPosition.above(2)) instanceof MechanicalPressBlockEntity press
                ? press.getPressingBehaviour() : null;
    }

    private void tickPress(ServerLevel server) {
        PressingBehaviour press = pressAbove();
        long now = server.getGameTime();
        boolean running = press != null && press.onBasin() && press.running;
        if (now < deadline && running && !startedInTime) {
            startedInTime = true;
            setChanged();
        }

        if (compacted && press != null && press.onBasin() && !press.running
                && press.finished && press.runningTicks > PressingBehaviour.CYCLE) {
            finishCompression(server);
            return;
        }
        if (now >= deadline && (!startedInTime || !running || now >= deadline + PRESS_GRACE_TICKS)) {
            releaseCaptive(server);
            updateCupState(server);
            return;
        }
        if (!running && now < deadline && (startedInTime || inputInventory.getStackInSlot(0).isEmpty())) {
            // Если пресс отменил цикл (например, при выгрузке чанка), можно запустить его заново.
            startedInTime = false;
            compacted = false;
            armRecipe();
        }
    }

    private void armRecipe() {
        inputInventory.setStackInSlot(0, new ItemStack(ModItems.CAPTURED_SLAG.get()));
        notifyChangeOfContents();
        setChanged();
    }

    @Override
    public boolean acceptOutputs(List<ItemStack> items, List<FluidStack> fluids, boolean simulate) {
        if (captive == null || compacted || !fluids.isEmpty() || items.size() != 1
                || !items.getFirst().is(ModItems.SLAG_BLOCK_ITEM.get()) || items.getFirst().getCount() != 1) return false;

        if (!simulate) {
            PressingBehaviour press = pressAbove();
            if (press == null || !press.onBasin() || !press.running || press.runningTicks != PressingBehaviour.CYCLE / 2
                    || level.getGameTime() >= deadline + (startedInTime ? PRESS_GRACE_TICKS : 0)) return false;
            // Рецепт уже изъял внутренний предмет. Плата выдаётся только после полного хода пресса.
            compacted = true;
            setChanged();
        }
        return true;
    }

    private void finishCompression(ServerLevel server) {
        var loot = net.minecraft.core.NonNullList.withSize(SlagLeechEntity.MAX_STOLEN_ITEMS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(captive.getCompound("StolenItems"), loot, server.registryAccess());
        ItemStack returnedBait = bait;
        clearCapture();
        updateCupState(server);

        for (ItemStack stack : loot) drop(server, stack);
        drop(server, returnedBait);
        drop(server, new ItemStack(ModItems.SLAG_BLOCK_ITEM.get()));
        server.playSound(null, worldPosition, SoundEvents.COMPRESSION_COMPLETE.get(), SoundSource.BLOCKS, 0.85F, 1.0F);
    }

    private void releaseCaptive(ServerLevel server) {
        CompoundTag saved = captive;
        clearCapture();
        SlagLeechEntity leech = ModEntityTypes.SLAG_LEECH.get().create(server);
        if (leech == null) return;
        leech.load(saved);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = worldPosition.relative(direction);
            leech.setPos(Vec3.atBottomCenterOf(side));
            if (server.noCollision(leech)) {
                leech.setDeltaMovement(Vec3.ZERO);
                server.addFreshEntity(leech);
                return;
            }
        }
        leech.setPos(Vec3.atBottomCenterOf(worldPosition.above()));
        leech.setDeltaMovement(Vec3.ZERO);
        server.addFreshEntity(leech);
    }

    private void clearCapture() {
        bait = ItemStack.EMPTY;
        captive = null;
        deadline = 0;
        startedInTime = false;
        compacted = false;
        inputInventory.setStackInSlot(0, ItemStack.EMPTY);
        setChanged();
    }

    private void drop(ServerLevel server, ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemEntity item = new ItemEntity(server, worldPosition.getX() + 0.5D, worldPosition.getY() + 0.8D,
                worldPosition.getZ() + 0.5D, stack);
        item.addTag(BAIT_HANDLED_TAG);
        item.setDefaultPickUpDelay();
        server.addFreshEntity(item);
    }

    private void updateCupState(ServerLevel server) {
        BlockState state = getBlockState().setValue(CompressionCupBlock.BAITED, !bait.isEmpty())
                .setValue(CompressionCupBlock.OCCUPIED, captive != null);
        server.setBlock(worldPosition, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        setChanged();
    }

    @Override
    public void destroy() {
        if (level instanceof ServerLevel server) {
            if (captive != null) releaseCaptive(server);
            else drop(server, bait);
            clearCapture();
        }
        super.destroy();
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (clientPacket) return;
        if (!bait.isEmpty()) tag.put("Bait", bait.save(registries));
        if (captive != null) {
            tag.put("Captive", captive.copy());
            tag.putLong("Deadline", deadline);
            tag.putBoolean("StartedInTime", startedInTime);
            tag.putBoolean("Compacted", compacted);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (clientPacket) return;
        bait = ItemStack.parseOptional(registries, tag.getCompound("Bait"));
        captive = tag.contains("Captive", Tag.TAG_COMPOUND) ? tag.getCompound("Captive").copy() : null;
        deadline = tag.getLong("Deadline");
        startedInTime = tag.getBoolean("StartedInTime");
        compacted = tag.getBoolean("Compacted");
    }
}

package org.kurw1k.create_slag_leech.base;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.event.BlockEntityBehaviourEvent;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.press.PressingBehaviour;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.fluid.SmartFluidTankBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;
import org.kurw1k.create_slag_leech.entity.SoundEvents;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;
import org.kurw1k.create_slag_leech.index.ModItems;

import java.util.UUID;

@EventBusSubscriber(modid = CreateSlagLeech.MOD_ID)
public class BasinTrapBehaviour extends BlockEntityBehaviour implements SlagLeechTrap {
    public static final int CAPTURE_TICKS = 5 * 60 * 20;
    private static final int PRESS_GRACE_TICKS = PressingBehaviour.CYCLE + 20;
    private static final BehaviourType<BasinTrapBehaviour> TYPE = new BehaviourType<>("Slag Leech Trap");
    private static final String SAVE_KEY = "SlagLeechTrap";
    private static final String OCCUPIED_KEY = "SlagLeechOccupied";
    private static final String HANDLED_BASIN = "create_slag_leech.handled_basin";
    private static final AABB OPENING = new AABB(2 / 16.0, 0, 2 / 16.0, 14 / 16.0, 1, 14 / 16.0);

    private final BasinBlockEntity basin;
    private ItemStack bait = ItemStack.EMPTY;
    private CompoundTag captive;
    private long deadline;
    private UUID stroke;
    private boolean compressed;
    private boolean captiveVisible;

    private BasinTrapBehaviour(BasinBlockEntity basin) {
        super(basin);
        this.basin = basin;
    }

    @SubscribeEvent
    public static void attach(BlockEntityBehaviourEvent event) {
        event.forType(AllBlockEntityTypes.BASIN.get(), basin -> event.attach(new BasinTrapBehaviour(basin)));
    }

    public static BasinTrapBehaviour get(BlockEntity blockEntity) {
        return BlockEntityBehaviour.get(blockEntity, TYPE);
    }

    @Override
    public BehaviourType<BasinTrapBehaviour> getType() {
        return TYPE;
    }

    @Override
    public boolean canLure() {
        return findBaitSlot() >= 0;
    }

    public boolean isOccupied() {
        return captive != null;
    }

    public boolean isCaptiveVisible() {
        return captiveVisible;
    }

    private int findBaitSlot() {
        if (isOccupied() || !bait.isEmpty() || !basin.getFilter().getFilter().isEmpty()
                || !basin.getOutputInventory().isEmpty()
                || !basin.getTanks().both(SmartFluidTankBehaviour::isEmpty)) return -1;

        int baitSlot = -1;
        var input = basin.getInputInventory();
        for (int slot = 0; slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (baitSlot >= 0 || stack.getCount() != 1 || !stack.is(AllItems.BRASS_INGOT.get())) return -1;
            baitSlot = slot;
        }
        return baitSlot;
    }

    public static boolean isTrapPayout(ItemEntity item, BlockPos basinPos) {
        CompoundTag data = item.getPersistentData();
        return data.contains(HANDLED_BASIN, Tag.TAG_LONG) && data.getLong(HANDLED_BASIN) == basinPos.asLong();
    }

    public static boolean isInside(SlagLeechEntity leech, BlockPos pos) {
        AABB box = leech.getBoundingBox();
        AABB mouth = OPENING.move(pos);
        return box.minX >= mouth.minX && box.maxX <= mouth.maxX
                && box.minZ >= mouth.minZ && box.maxZ <= mouth.maxZ
                && box.minY >= pos.getY() && box.minY <= pos.getY() + 0.25D;
    }

    @Override
    public boolean capture(SlagLeechEntity leech) {
        if (!(getWorld() instanceof ServerLevel level) || leech.level() != level || !leech.isAlive()
                || !isInside(leech, getPos()) || !level.noCollision(leech)) return false;
        int baitSlot = findBaitSlot();
        if (baitSlot < 0) return false;

        bait = basin.getInputInventory().extractItem(baitSlot, 1, false);
        if (bait.isEmpty()) return false;
        captive = leech.saveWithoutId(new CompoundTag());
        deadline = level.getGameTime() + CAPTURE_TICKS;
        leech.discard();
        basin.notifyUpdate();
        return true;
    }

    @Override
    public void tick() {
        if (!(getWorld() instanceof ServerLevel level)) return;
        if (!isOccupied()) {
            if (!bait.isEmpty()) restoreLegacyBait(level);
            if (level.getGameTime() % 20 == 0 && canLure()) {
                Vec3 center = Vec3.atBottomCenterOf(getPos());
                level.sendParticles(ParticleTypes.WAX_ON, center.x, center.y + 0.65D, center.z, 1, 0.12D, 0.05D, 0.12D, 0.01D);
            }
            return;
        }
        if (level.getGameTime() % 20 == 0) {
            Vec3 center = Vec3.atBottomCenterOf(getPos());
            level.sendParticles(ParticleTypes.ITEM_SLIME, center.x, center.y + 0.65, center.z, 2, 0.12, 0.05, 0.12, 0.01);
        }

        MechanicalPressBlockEntity press = level.getBlockEntity(getPos().above(2)) instanceof MechanicalPressBlockEntity machine
                ? machine : null;
        TrapPress trapPress = (TrapPress) press;
        boolean running = trapPress != null && ownsStroke(trapPress.slagLeech$getStroke())
                && press.getPressingBehaviour().running && press.getPressingBehaviour().onBasin();
        long now = level.getGameTime();
        if (now >= deadline && (!running || now >= deadline + PRESS_GRACE_TICKS)) {
            if (running) trapPress.slagLeech$abortStroke();
            release(level);
        } else if (!running && now < deadline && basin.isEmpty() && press != null
                && press.isSpeedRequirementFulfilled() && press.getSpeed() != 0 && !press.getPressingBehaviour().running) {
            stroke = UUID.randomUUID();
            compressed = false;
            trapPress.slagLeech$startStroke(stroke);
            basin.setChanged();
        }
    }

    public boolean ownsStroke(UUID candidate) {
        return isOccupied() && stroke != null && stroke.equals(candidate);
    }

    public void compress(UUID candidate) {
        if (ownsStroke(candidate)) {
            compressed = true;
            basin.setChanged();
        }
    }

    public void finish(UUID candidate) {
        if (!(getWorld() instanceof ServerLevel level) || !ownsStroke(candidate) || !compressed) return;
        if (level.getGameTime() >= deadline + PRESS_GRACE_TICKS) {
            release(level);
            return;
        }
        var loot = NonNullList.withSize(SlagLeechEntity.MAX_STOLEN_ITEMS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(captive.getCompound("StolenItems"), loot, level.registryAccess());
        ItemStack returnedBait = bait;
        clear();
        for (ItemStack stack : loot) drop(level, stack);
        drop(level, returnedBait);
        drop(level, new ItemStack(ModItems.SLAG_BLOCK_ITEM.get()));
        level.playSound(null, getPos(), SoundEvents.COMPRESSION_COMPLETE.get(), SoundSource.BLOCKS, 0.85F, 1.0F);
    }

    private void release(ServerLevel level) {
        CompoundTag saved = captive;
        clear();
        SlagLeechEntity leech = ModEntityTypes.SLAG_LEECH.get().create(level);
        if (leech == null) return;
        leech.load(saved);
        leech.setDeltaMovement(Vec3.ZERO);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            leech.setPos(Vec3.atBottomCenterOf(getPos().relative(direction)));
            if (level.noCollision(leech)) {
                level.addFreshEntity(leech);
                return;
            }
        }
        leech.setPos(Vec3.atBottomCenterOf(getPos().above()));
        level.addFreshEntity(leech);
    }

    private void restoreLegacyBait(ServerLevel level) {
        // В старых мирах приманка до захвата хранилась отдельно, а не в инвентаре чаши.
        ItemStack remainder = ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), bait, false);
        bait = ItemStack.EMPTY;
        drop(level, remainder);
        basin.notifyUpdate();
    }

    private void clear() {
        bait = ItemStack.EMPTY;
        captive = null;
        deadline = 0;
        stroke = null;
        compressed = false;
        basin.notifyUpdate();
    }

    private void drop(ServerLevel level, ItemStack stack) {
        if (stack.isEmpty()) return;
        Vec3 center = Vec3.atBottomCenterOf(getPos());
        ItemEntity item = new ItemEntity(level, center.x, center.y + 0.8, center.z, stack);
        item.getPersistentData().putLong(HANDLED_BASIN, getPos().asLong());
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    @Override
    public void destroy() {
        if (!(getWorld() instanceof ServerLevel level)) return;
        if (isOccupied()) release(level);
        else if (!bait.isEmpty()) {
            drop(level, bait);
            clear();
        }
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (clientPacket) {
            captiveVisible = tag.getBoolean(OCCUPIED_KEY);
            return;
        }
        CompoundTag trap = tag.getCompound(SAVE_KEY);
        bait = ItemStack.parseOptional(registries, trap.getCompound("Bait"));
        captive = trap.contains("Captive", Tag.TAG_COMPOUND) ? trap.getCompound("Captive").copy() : null;
        deadline = trap.getLong("Deadline");
        stroke = trap.hasUUID("Stroke") ? trap.getUUID("Stroke") : null;
        compressed = trap.getBoolean("Compressed");
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (clientPacket) {
            if (isOccupied()) tag.putBoolean(OCCUPIED_KEY, true);
            return;
        }
        if (bait.isEmpty()) return;
        CompoundTag trap = new CompoundTag();
        trap.put("Bait", bait.save(registries));
        if (isOccupied()) {
            trap.put("Captive", captive.copy());
            trap.putLong("Deadline", deadline);
            if (stroke != null) trap.putUUID("Stroke", stroke);
            trap.putBoolean("Compressed", compressed);
        }
        tag.put(SAVE_KEY, trap);
    }
}

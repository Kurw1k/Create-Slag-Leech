package org.kurw1k.create_slag_leech.entity;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.kurw1k.create_slag_leech.base.BasinTrapBehaviour;
import org.kurw1k.create_slag_leech.base.SlagLeechTrap;

import java.util.EnumSet;
import java.util.function.IntSupplier;

public class SlagLeechEntity extends Monster {
    public static final int MAX_STOLEN_ITEMS = 64;
    private static final int MAX_PER_ITEM = 5;
    private final NonNullList<ItemStack> stolenItems = NonNullList.withSize(MAX_STOLEN_ITEMS, ItemStack.EMPTY);
    private int theftCooldown;
    private Vec3 basinMovement;

    public SlagLeechEntity(EntityType<? extends SlagLeechEntity> entityType, Level level) {
        super(entityType, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 16.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.20D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new BeltStealGoal());
        goalSelector.addGoal(2, new CupOrChestGoal());
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.8D));
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        playSound(SoundEvents.SLAG_LEECH_STEP.get(), 0.4F, 0.9F + random.nextFloat() * 0.2F);
    }

    @Override
    public void travel(Vec3 input) {
        if (basinMovement == null) {
            super.travel(input);
            return;
        }
        Vec3 movement = basinMovement;
        basinMovement = null;
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        move(MoverType.SELF, movement);
        calculateEntityAnimation(false);
    }

    @Override
    public void aiStep() {
        if (!level().isClientSide && theftCooldown > 0) {
            theftCooldown--;
        }
        super.aiStep();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("StolenItems", ContainerHelper.saveAllItems(new CompoundTag(), stolenItems, registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stolenItems.clear();
        ContainerHelper.loadAllItems(tag.getCompound("StolenItems"), stolenItems, registryAccess());
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return getStolenItemCount() == 0;
    }

    public int getStolenItemCount() {
        int count = 0;
        for (ItemStack stack : stolenItems) {
            count += stack.getCount();
        }
        return count;
    }

    private int spaceFor(ItemStack candidate) {
        if (candidate.isEmpty()) return 0;
        int sameItem = 0;
        int total = 0;
        for (ItemStack stack : stolenItems) {
            total += stack.getCount();
            if (stack.is(candidate.getItem())) sameItem += stack.getCount();
        }
        return Math.min(MAX_STOLEN_ITEMS - total, MAX_PER_ITEM - sameItem);
    }

    private int amountToSteal(ItemStack stack) {
        int limit = Math.min(stack.getCount(), spaceFor(stack));
        return limit > 0 ? 1 + random.nextInt(limit) : 0;
    }

    private void storeStolenStack(ItemStack stack) {
        for (int i = 0; i < stolenItems.size(); i++) {
            if (stolenItems.get(i).isEmpty()) {
                stolenItems.set(i, stack);
                theftCooldown = 100;
                return;
            }
        }
    }

    private static boolean isCreateItem(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("create");
    }

    private int findChestSlot(ChestBlockEntity chest) {
        // Не вскрываем сундуки с ещё не сгенерированным лутом.
        if (chest.getLootTable() != null) return -1;
        int fallback = -1;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            ItemStack stack = chest.getItem(slot);
            if (spaceFor(stack) <= 0) continue;
            if (isCreateItem(stack)) return slot;
            if (fallback == -1) fallback = slot;
        }
        return fallback;
    }

    private TransportedItemStack findBeltStack(BeltBlockEntity belt, BeltInventory inventory) {
        TransportedItemStack fallback = null;
        float center = belt.index + 0.5F;
        for (TransportedItemStack cargo : inventory.getTransportedItems()) {
            if (Math.abs(cargo.beltPosition - center) >= 0.5F || cargo.locked || cargo.lockedExternally
                    || spaceFor(cargo.stack) <= 0) continue;
            if (isCreateItem(cargo.stack)) return cargo;
            if (fallback == null) fallback = cargo;
        }
        return fallback;
    }

    private void stealFromBelt(BeltBlockEntity belt) {
        BeltInventory inventory = belt.getInventory();
        if (inventory == null) return;
        TransportedItemStack target = findBeltStack(belt, inventory);
        if (target == null) return;

        inventory.applyToEachWithin(belt.index + 0.5F, 0.5F, cargo -> {
            if (cargo != target) return TransportedResult.doNothing();
            int count = amountToSteal(cargo.stack);
            if (count == 0) return TransportedResult.doNothing();

            storeStolenStack(cargo.stack.copyWithCount(count));
            if (count == cargo.stack.getCount()) return TransportedResult.removeItem();
            TransportedItemStack remainder = cargo.copy();
            remainder.stack.shrink(count);
            return TransportedResult.convertTo(remainder);
        });
    }

    private boolean canSteal() {
        return theftCooldown == 0 && getStolenItemCount() < MAX_STOLEN_ITEMS
                && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    static boolean chooseCup(boolean cupAvailable, boolean chestAvailable, IntSupplier roll) {
        return cupAvailable && (!chestAvailable || roll.getAsInt() < 3);
    }

    int rollCupChoice() {
        return random.nextInt(10);
    }

    private final class BeltStealGoal extends MoveToBlockGoal {
        private BeltStealGoal() {
            super(SlagLeechEntity.this, 1.0D, 8, 2);
        }

        @Override
        public boolean canUse() {
            return canSteal() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return canSteal() && super.canContinueToUse();
        }

        @Override
        protected boolean isValidTarget(LevelReader level, BlockPos pos) {
            return level.hasChunkAt(pos)
                    && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                    && level.getBlockEntity(pos) instanceof BeltBlockEntity belt
                    && !belt.covered && belt.getSpeed() != 0
                    && belt.getInventory() instanceof BeltInventory inventory
                    && findBeltStack(belt, inventory) != null;
        }

        @Override
        public double acceptedDistance() {
            return 0.9D;
        }

        @Override
        public void tick() {
            super.tick();
            if (isReachedTarget() && canSteal() && isValidTarget(level(), blockPos)
                    && level().getBlockEntity(blockPos) instanceof BeltBlockEntity belt) {
                stealFromBelt(belt);
            }
        }
    }

    private record Approach(BlockPos block, BlockPos stand, boolean cup, Path path) {}

    private enum BasinEntry { ALIGN, CLIMB, CROSS, DESCEND }

    private final class CupOrChestGoal extends Goal {
        private static final int SEARCH_DELAY = 20;
        private static final double RIM_CLEARANCE = 1.05D;
        private static final double CLIMB_SPEED = 0.14D;
        private Approach target;
        private long nextSearch;
        private long attemptEnds;
        private BasinEntry basinEntry;
        private int blockedTicks;
        private Vec3 lastEntryPosition;

        private CupOrChestGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (target != null) {
                if (targetStillValid()) {
                    Approach updated = target.cup() && BasinTrapBehaviour.get(level().getBlockEntity(target.block())) != null
                            ? basinApproach(target.block()) : approach(target.block(), target.cup());
                    if (updated != null) {
                        target = updated;
                        return true;
                    }
                }
                finishAttempt();
            }
            long now = level().getGameTime();
            if (now < nextSearch || theftCooldown > 0) return false;
            nextSearch = now + SEARCH_DELAY;

            boolean checkChests = canSteal();
            Approach cup = null;
            Approach chest = null;
            for (BlockPos pos : BlockPos.withinManhattan(blockPosition(), 8, 2, 8)) {
                if (!level().hasChunkAt(pos)) continue;
                var blockEntity = level().getBlockEntity(pos);
                SlagLeechTrap trap = cup == null ? SlagLeechTrap.find(blockEntity) : null;
                if (trap != null && trap.canLure()) {
                    cup = trap instanceof BasinTrapBehaviour ? basinApproach(pos) : approach(pos, true);
                } else if (chest == null && checkChests && blockEntity instanceof ChestBlockEntity candidate
                        && findChestSlot(candidate) >= 0) {
                    chest = approach(pos, false);
                }
                if (cup != null && (chest != null || !checkChests)) break;
            }
            target = chooseCup(cup != null, chest != null, SlagLeechEntity.this::rollCupChoice) ? cup : chest;
            attemptEnds = now + 200;
            return target != null;
        }

        private Approach basinApproach(BlockPos block) {
            if (BasinTrapBehaviour.isInside(SlagLeechEntity.this, block)) {
                return new Approach(block.immutable(), blockPosition(), true, null);
            }
            Vec3 center = Vec3.atBottomCenterOf(block).add(0, RIM_CLEARANCE, 0);
            if (!clearsBlocks(getBoundingBox().move(center.subtract(position())))) return null;
            for (int dy = -1; dy <= 1; dy++) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos stand = block.relative(side).above(dy);
                    if (!clear(stand)) continue;
                    double floor = WalkNodeEvaluator.getFloorLevel(level(), stand);
                    if (floor <= stand.getY() - 1 || floor > center.y) continue;
                    Vec3 feet = new Vec3(stand.getX() + 0.5D, floor, stand.getZ() + 0.5D);
                    var atFeet = getBoundingBox().move(feet.subtract(position()));
                    double climb = center.y - floor;
                    var atRim = atFeet.move(0, climb, 0);
                    if (!clearsBlocks(atFeet.expandTowards(0, climb, 0))
                            || !clearsBlocks(atRim.expandTowards(center.x - feet.x, 0, center.z - feet.z))) continue;
                    Approach candidate = pathTo(block, stand, true);
                    if (candidate != null) return candidate;
                }
            }
            return pathTo(block, block.above(), true);
        }

        private boolean clearsBlocks(AABB box) {
            return !level().getBlockCollisions(SlagLeechEntity.this, box).iterator().hasNext();
        }

        private Approach approach(BlockPos block, boolean cup) {
            BlockPos top = block.above();
            if (!clear(top)) return null;
            Approach above = pathTo(block, top, cup);
            if (above != null) return above;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos stand = block.relative(side);
                if (!clear(stand)) continue;
                Approach sidePath = pathTo(block, stand, cup);
                if (sidePath != null) return sidePath;
            }
            return null;
        }

        private Approach pathTo(BlockPos block, BlockPos stand, boolean cup) {
            if (atStand(stand)) return new Approach(block.immutable(), stand, cup, null);
            Path path = getNavigation().createPath(stand, 0);
            if (path == null || !path.canReach() || path.getEndNode() == null
                    || !path.getEndNode().asBlockPos().equals(stand)) return null;
            return new Approach(block.immutable(), stand, cup, path);
        }

        private boolean clear(BlockPos pos) {
            return level().hasChunkAt(pos) && level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty();
        }

        private boolean atStand(BlockPos stand) {
            Vec3 center = Vec3.atBottomCenterOf(stand);
            return Math.abs(getY() - center.y) <= 0.7D
                    && position().subtract(center).horizontalDistanceSqr() <= 0.25D;
        }

        private boolean targetStillValid() {
            if (target == null || level().getGameTime() >= attemptEnds || !level().hasChunkAt(target.block())
                    || !clear(target.block().above())) return false;
            var blockEntity = level().getBlockEntity(target.block());
            if (target.cup()) {
                SlagLeechTrap trap = SlagLeechTrap.find(blockEntity);
                return trap != null && trap.canLure();
            }
            return blockEntity instanceof ChestBlockEntity chest && getStolenItemCount() < MAX_STOLEN_ITEMS
                    && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) && findChestSlot(chest) >= 0;
        }

        @Override
        public void start() {
            if (target.path() != null) getNavigation().moveTo(target.path(), 1.0D);
        }

        @Override
        public boolean canContinueToUse() {
            return targetStillValid();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (!targetStillValid()) {
                finishAttempt();
                return;
            }
            if (basinEntry != null) {
                enterBasin();
                return;
            }
            if (!atStand(target.stand())) {
                if (getNavigation().isDone() || getNavigation().isStuck()) finishAttempt();
                return;
            }
            var blockEntity = level().getBlockEntity(target.block());
            if (target.cup()) {
                SlagLeechTrap trap = SlagLeechTrap.find(blockEntity);
                if (trap instanceof BasinTrapBehaviour) {
                    basinEntry = BasinEntry.ALIGN;
                    getNavigation().stop();
                    setDeltaMovement(Vec3.ZERO);
                    enterBasin();
                    return;
                }
                if (trap != null) trap.capture(SlagLeechEntity.this);
            } else if (canSteal() && blockEntity instanceof ChestBlockEntity chest) {
                int slot = findChestSlot(chest);
                if (slot >= 0) {
                    int count = amountToSteal(chest.getItem(slot));
                    if (count > 0) storeStolenStack(chest.removeItem(slot, count));
                }
            } else {
                return;
            }
            finishAttempt();
        }

        private void enterBasin() {
            BlockPos block = target.block();
            var trap = BasinTrapBehaviour.get(level().getBlockEntity(block));
            if (trap == null) {
                finishAttempt();
                return;
            }
            if (BasinTrapBehaviour.isInside(SlagLeechEntity.this, block)) {
                trap.capture(SlagLeechEntity.this);
                finishAttempt();
                return;
            }

            if (lastEntryPosition != null && position().distanceToSqr(lastEntryPosition) < 0.000001D) {
                if (++blockedTicks >= 8) {
                    finishAttempt();
                    return;
                }
            } else {
                blockedTicks = 0;
            }
            lastEntryPosition = position();

            Vec3 center = Vec3.atBottomCenterOf(block);
            Vec3 stand = Vec3.atBottomCenterOf(target.stand());
            double rim = center.y + RIM_CLEARANCE;
            // Сначала выравниваемся снаружи, затем перелезаем через бортик и опускаемся внутрь.
            if (basinEntry == BasinEntry.ALIGN && (target.stand().equals(block.above()) || getY() >= rim)) {
                basinEntry = BasinEntry.CROSS;
            }
            if (basinEntry == BasinEntry.ALIGN && horizontalDistanceToSqr(stand) < 0.000001D) {
                basinEntry = BasinEntry.CLIMB;
            }
            if (basinEntry == BasinEntry.CLIMB && getY() >= rim - 0.001D) basinEntry = BasinEntry.CROSS;
            if (basinEntry == BasinEntry.CROSS && horizontalDistanceToSqr(center) < 0.000001D) {
                basinEntry = BasinEntry.DESCEND;
            }
            Vec3 destination = switch (basinEntry) {
                case ALIGN -> new Vec3(stand.x, getY(), stand.z);
                case CLIMB -> new Vec3(getX(), rim, getZ());
                case CROSS -> new Vec3(center.x, Math.max(rim, getY()), center.z);
                case DESCEND -> center;
            };
            Vec3 step = destination.subtract(position());
            basinMovement = step.lengthSqr() > CLIMB_SPEED * CLIMB_SPEED ? step.normalize().scale(CLIMB_SPEED) : step;
        }

        private double horizontalDistanceToSqr(Vec3 point) {
            return position().subtract(point).horizontalDistanceSqr();
        }

        @Override
        public void stop() {
            getNavigation().stop();
            resetBasinEntry();
            // При временном перехвате движения ремнём оставляем прежнюю цель.
            if (!targetStillValid()) finishAttempt();
        }

        private void resetBasinEntry() {
            basinEntry = null;
            basinMovement = null;
            lastEntryPosition = null;
            blockedTicks = 0;
        }

        private void finishAttempt() {
            getNavigation().stop();
            resetBasinEntry();
            target = null;
            nextSearch = level().getGameTime() + SEARCH_DELAY;
        }
    }
}

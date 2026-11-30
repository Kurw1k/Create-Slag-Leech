package org.kurw1k.create_slag_leech.entity;

import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltHelper;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.kurw1k.create_slag_leech.base.BasinTrapBehaviour;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.kurw1k.create_slag_leech.base.SlagLeechTrap;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;

public class SlagLeechEntity extends Monster {
    public static final int MAX_STOLEN_ITEMS = 64;
    private static final int MAX_PER_ITEM = 5;
    private static final int CAMOUFLAGE_TICKS = 40;
    private static final EntityDataAccessor<Boolean> CAMOUFLAGED =
            SynchedEntityData.defineId(SlagLeechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<ItemStack> FIRST_LOOT =
            SynchedEntityData.defineId(SlagLeechEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> SECOND_LOOT =
            SynchedEntityData.defineId(SlagLeechEntity.class, EntityDataSerializers.ITEM_STACK);

    private final NonNullList<ItemStack> stolenItems = NonNullList.withSize(MAX_STOLEN_ITEMS, ItemStack.EMPTY);
    private int theftCooldown;
    private long nextBeltCaptureCheck;
    private int nextCamouflage;
    private int camouflageEnds;
    private Vec3 guidedMovement;
    private BeltStealGoal beltGoal;
    private Vec3 beltRideStart;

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
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType reason) {
        // Освещение фабрики не мешает спавну; свободное место проверяется отдельно.
        return reason == MobSpawnType.NATURAL || super.checkSpawnRules(level, reason);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CAMOUFLAGED, false);
        builder.define(FIRST_LOOT, ItemStack.EMPTY);
        builder.define(SECOND_LOOT, ItemStack.EMPTY);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        beltGoal = new BeltStealGoal();
        goalSelector.addGoal(1, beltGoal);
        goalSelector.addGoal(2, new CupOrChestGoal());
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.8D));
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        playSound(SoundEvents.SLAG_LEECH_STEP.get(), 0.4F, 0.9F + random.nextFloat() * 0.2F);
    }

    @Override
    public void travel(Vec3 input) {
        if (guidedMovement == null) {
            super.travel(input);
            return;
        }
        Vec3 movement = guidedMovement;
        guidedMovement = null;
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
    public void tick() {
        Vec3 before = position();
        super.tick();
        if (level().isClientSide) return;

        boolean resting = isAlive() && onGround() && !isInLiquid() && hurtTime == 0
                && getNavigation().isDone() && position().distanceToSqr(before) < 0.000004D;
        if (isCamouflaged()) {
            if (!resting || tickCount >= camouflageEnds) reveal();
        } else if (nextCamouflage == 0) {
            reveal();
        } else if (resting && tickCount >= nextCamouflage) {
            camouflageEnds = tickCount + CAMOUFLAGE_TICKS;
            entityData.set(CAMOUFLAGED, true);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean damaged = super.hurt(source, amount);
        if (damaged && isCamouflaged() && !level().isClientSide) reveal();
        return damaged;
    }

    private void reveal() {
        entityData.set(CAMOUFLAGED, false);
        nextCamouflage = tickCount + 240 + random.nextInt(361);
    }

    public boolean isCamouflaged() {
        return entityData.get(CAMOUFLAGED);
    }

    public ItemStack getDisplayedLoot(int index) {
        return entityData.get(index == 0 ? FIRST_LOOT : SECOND_LOOT);
    }

    private void updateDisplayedLoot() {
        ItemStack first = ItemStack.EMPTY;
        ItemStack second = ItemStack.EMPTY;
        for (int i = stolenItems.size() - 1; i >= 0; i--) {
            ItemStack stack = stolenItems.get(i);
            if (stack.isEmpty()) continue;
            if (first.isEmpty()) first = stack;
            else if (!stack.is(first.getItem())) {
                second = stack;
                break;
            }
        }
        entityData.set(FIRST_LOOT, first.copyWithCount(1));
        entityData.set(SECOND_LOOT, second.copyWithCount(1));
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
        updateDisplayedLoot();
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
                updateDisplayedLoot();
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

    private BeltBlockEntity availableBelt(BlockPos pos) {
        if (!level().hasChunkAt(pos) || !(level().getBlockEntity(pos) instanceof BeltBlockEntity belt)
                || belt.getController() == null || belt.covered || belt.getBeltMovementSpeed() == 0
                || !BeltBlock.canTransportObjects(belt.getBlockState())) return null;
        return belt;
    }

    public boolean rideBeltWhileChasing(BeltBlockEntity controller) {
        if (level().isClientSide || !canSteal() || !isAlive() || isNoAi() || isPassenger() || isVehicle()) return false;
        BeltBlockEntity segment = beltUnderFeet();
        if (segment == null || !controller.getBlockPos().equals(segment.getController())
                || !beltGoal.isChasingOn(controller)) return false;

        long now = level().getGameTime();
        if (now >= nextBeltCaptureCheck) {
            nextBeltCaptureCheck = now + 20;
            if (rollBeltCapture() && BeltJamBehaviour.tryCapture(segment, this)) return false;
        }
        beltRideStart = position();
        return true;
    }

    public void finishBeltRide() {
        Vec3 before = beltRideStart;
        beltRideStart = null;
        if (before != null) beltGoal.recordRideProgress(position().subtract(before).horizontalDistanceSqr() > 1.0E-8D);
    }

    private BeltBlockEntity beltUnderFeet() {
        if (!onGround()) return null;
        BlockPos pos = BlockPos.containing(getX(), getY() - 0.06D, getZ());
        BeltBlockEntity segment = availableBelt(pos);
        if (segment == null) return null;
        var surface = segment.getBlockState().getCollisionShape(level(), pos).move(pos.getX(), pos.getY(), pos.getZ());
        var feet = Shapes.create(new AABB(getX() - 0.10D, getY() - 0.07D, getZ() - 0.10D,
                getX() + 0.10D, getY(), getZ() + 0.10D));
        return Shapes.joinIsNotEmpty(surface, feet, BooleanOp.AND) ? segment : null;
    }

    protected boolean rollBeltCapture() {
        return random.nextInt(12) == 0;
    }

    public void onReleasedFromBelt() {
        nextBeltCaptureCheck = level().getGameTime() + 100;
    }

    private boolean canTake(TransportedItemStack cargo) {
        return !cargo.locked && !cargo.lockedExternally && spaceFor(cargo.stack) > 0;
    }

    private TransportedItemStack findMovingCargo(BeltBlockEntity controller, boolean withinReach) {
        TransportedItemStack best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        Vec3 eyes = getEyePosition();
        BeltInventory inventory = controller.getInventory();
        if (inventory == null) return null;
        for (TransportedItemStack cargo : inventory.getTransportedItems()) {
            if (!isMovingCargo(controller, cargo)) continue;
            Vec3 position = BeltHelper.getVectorForOffset(controller, cargo.beltPosition).add(0, 0.4D, 0);
            double distance = eyes.distanceToSqr(position);
            if (withinReach && (distance > 1.0D || !canReachCargo(controller, cargo, eyes, position))) continue;
            if (best == null || (isCreateItem(cargo.stack) == isCreateItem(best.stack) ? distance < bestDistance
                    : isCreateItem(cargo.stack))) {
                best = cargo;
                bestDistance = distance;
            }
        }
        return best;
    }

    private boolean canReachCargo(BeltBlockEntity controller, TransportedItemStack cargo, Vec3 from, Vec3 to) {
        var hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        BlockPos cargoPos = BeltHelper.getPositionForOffset(controller, (int) Math.floor(cargo.beltPosition));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(cargoPos);
    }

    private boolean isMovingCargo(BeltBlockEntity controller, TransportedItemStack cargo) {
        if (cargo == null || !canTake(cargo) || cargo.beltPosition == cargo.prevBeltPosition) return false;
        int index = (int) Math.floor(cargo.beltPosition);
        if (index < 0 || index >= controller.beltLength) return false;
        BlockPos pos = BeltHelper.getPositionForOffset(controller, index);
        BeltBlockEntity segment = availableBelt(pos);
        return segment != null && controller.getBlockPos().equals(segment.getController());
    }

    private boolean stealFromBelt(BeltBlockEntity feet, BeltBlockEntity controller) {
        if (!controller.getBlockPos().equals(feet.getController())) return false;
        TransportedItemStack selected = findMovingCargo(controller, true);
        if (selected == null) return false;
        BeltInventory inventory = controller.getInventory();
        inventory.applyToEachWithin(selected.beltPosition, 0.01F, cargo -> {
            if (cargo != selected) return TransportedResult.doNothing();
            int count = amountToSteal(cargo.stack);
            if (count == 0) return TransportedResult.doNothing();

            storeStolenStack(cargo.stack.copyWithCount(count));
            if (count == cargo.stack.getCount()) return TransportedResult.removeItem();
            TransportedItemStack remainder = cargo.copy();
            remainder.stack.shrink(count);
            return TransportedResult.convertTo(remainder);
        });
        return theftCooldown > 0;
    }

    private boolean canSeekBelt() {
        return getStolenItemCount() < MAX_STOLEN_ITEMS && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private boolean canSteal() {
        return theftCooldown == 0 && canSeekBelt();
    }

    private boolean clearsBlocks(AABB box) {
        return !level().getBlockCollisions(this, box).iterator().hasNext();
    }

    private void guideTowards(Vec3 destination, double speed) {
        Vec3 step = destination.subtract(position());
        guidedMovement = step.lengthSqr() > speed * speed ? step.normalize().scale(speed) : step;
    }

    static boolean chooseCup(boolean cupAvailable, boolean chestAvailable, IntSupplier roll) {
        return cupAvailable && (!chestAvailable || roll.getAsInt() < 3);
    }

    int rollCupChoice() {
        return random.nextInt(10);
    }

    private record BeltApproach(BlockPos controller, BlockPos segment, Vec3 landing, Vec3 footing, Path path) {}

    private final class BeltStealGoal extends Goal {
        private static final int SEARCH_DELAY = 6;
        private static final int APPROACH_TICKS = 160;
        private static final int CARGO_GRACE_TICKS = 40;
        private static final double MOUNT_SPEED = 0.18D;
        private BeltApproach target;
        private long nextSearch;
        private long attemptEnds;
        private long lastCargo;
        private long blockedUntil;
        private BlockPos blockedController;
        private boolean chasing;
        private int blockedRideTicks;
        private int blockedMountTicks;
        private Vec3 lastMountPosition;

        private BeltStealGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return findTarget(false);
        }

        private boolean findTarget(boolean beforeChestTheft) {
            if (!canSeekBelt()) return false;
            BeltBlockEntity controller = controllerForTarget();
            if (controller != null && findMovingCargo(controller, false) != null) return true;
            long now = level().getGameTime();
            if (!beforeChestTheft && now < nextSearch) return false;
            nextSearch = now + SEARCH_DELAY;
            target = search();
            return target != null;
        }

        private BeltApproach search() {
            Map<BlockPos, BeltApproach> entrances = new LinkedHashMap<>();
            Map<BlockPos, BeltApproach> tops = new LinkedHashMap<>();
            Set<BlockPos> inspected = new HashSet<>();
            Set<BlockPos> loadedWithCargo = new HashSet<>();
            BeltBlockEntity feet = beltUnderFeet();
            long now = level().getGameTime();
            for (BlockPos pos : BlockPos.withinManhattan(blockPosition(), 8, 2, 8)) {
                BeltBlockEntity belt = availableBelt(pos);
                if (belt == null || (now < blockedUntil && belt.getController().equals(blockedController))) continue;
                BlockPos key = belt.getController();
                if (inspected.add(key)) {
                    BeltBlockEntity controller = belt.getControllerBE();
                    if (controller != null && findMovingCargo(controller, false) != null) loadedWithCargo.add(key);
                }
                if (!loadedWithCargo.contains(key)) continue;
                BlockPos segment = belt.getBlockPos();
                if (feet != null && key.equals(feet.getController())) {
                    return new BeltApproach(key, segment, null, null, null);
                }
                Vec3 landing = surfaceCenter(belt);
                if (landing == null) continue;
                tops.putIfAbsent(segment.above(), new BeltApproach(key, segment, landing, null, null));
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    for (int dy = 1; dy >= -1; dy--) {
                        BlockPos stand = segment.relative(side).above(dy);
                        if (entrances.containsKey(stand)) continue;
                        Vec3 footing = mountFooting(stand, landing);
                        if (footing != null) entrances.put(stand, new BeltApproach(key, segment, landing, footing, null));
                    }
                }
            }
            for (BeltApproach entry : entrances.values()) {
                if (atFooting(entry.footing())) return entry;
            }
            BeltApproach entry = reachable(entrances);
            return entry != null ? entry : reachable(tops);
        }

        private BeltApproach reachable(Map<BlockPos, BeltApproach> stands) {
            if (stands.isEmpty()) return null;
            Path path = getNavigation().createPath(stands.keySet(), 0);
            if (path == null || !path.canReach() || path.getEndNode() == null) return null;
            BeltApproach approach = stands.get(path.getEndNode().asBlockPos());
            return approach == null ? null : new BeltApproach(approach.controller(), approach.segment(),
                    approach.landing(), approach.footing(), path);
        }

        private Vec3 surfaceCenter(BeltBlockEntity belt) {
            BlockPos pos = belt.getBlockPos();
            var shape = belt.getBlockState().getCollisionShape(level(), pos);
            if (shape.isEmpty()) return null;
            Vec3 center = Vec3.atBottomCenterOf(pos).add(0, shape.max(Direction.Axis.Y), 0);
            return clearsBlocks(getBoundingBox().move(center.subtract(position()))) ? center : null;
        }

        private Vec3 mountFooting(BlockPos stand, Vec3 landing) {
            if (!clear(stand)) return null;
            double floor = WalkNodeEvaluator.getFloorLevel(level(), stand);
            if (floor <= stand.getY() - 1 || landing.y - floor > 1.0D || floor - landing.y > 0.5D) return null;
            Vec3 footing = new Vec3(stand.getX() + 0.5D, floor, stand.getZ() + 0.5D);
            double lift = Math.max(0, landing.y - floor);
            AABB start = getBoundingBox().move(footing.subtract(position()));
            AABB lifted = start.move(0, lift, 0);
            return clearsBlocks(start.expandTowards(0, lift, 0))
                    && clearsBlocks(lifted.expandTowards(landing.x - footing.x, 0, landing.z - footing.z)) ? footing : null;
        }

        private boolean atFooting(Vec3 footing) {
            return Math.abs(getY() - footing.y) <= 0.12D && position().subtract(footing).horizontalDistanceSqr() <= 0.36D;
        }

        private BeltBlockEntity controllerForTarget() {
            if (target == null || !level().hasChunkAt(target.controller())) return null;
            if (!(level().getBlockEntity(target.controller()) instanceof BeltBlockEntity controller)
                    || !controller.isController() || controller.getBeltMovementSpeed() == 0) return null;
            return controller;
        }

        private boolean isChasingOn(BeltBlockEntity controller) {
            return chasing && target != null && target.controller().equals(controller.getBlockPos())
                    && level().getGameTime() < attemptEnds && findMovingCargo(controller, false) != null;
        }

        @Override
        public void start() {
            long now = level().getGameTime();
            attemptEnds = now + APPROACH_TICKS;
            lastCargo = now;
            chasing = true;
            blockedRideTicks = 0;
            blockedMountTicks = 0;
            lastMountPosition = null;
            if (target.path() != null) getNavigation().moveTo(target.path(), 1.2D);
        }

        @Override
        public boolean canContinueToUse() {
            return canSeekBelt() && target != null && level().getGameTime() < attemptEnds;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (target == null || !canSeekBelt()) return;
            BeltBlockEntity controller = controllerForTarget();
            if (controller == null) {
                finishApproach(false);
                return;
            }
            long now = level().getGameTime();
            TransportedItemStack cargo = findMovingCargo(controller, false);
            if (cargo != null) lastCargo = now;
            else if (now - lastCargo >= CARGO_GRACE_TICKS) {
                finishApproach(false);
                return;
            }

            BeltBlockEntity feet = beltUnderFeet();
            if (feet != null && target.controller().equals(feet.getController())) {
                getNavigation().stop();
                guidedMovement = null;
                if (cargo != null && canSteal()) {
                    if (stealFromBelt(feet, controller)) {
                        finishApproach(false);
                        return;
                    }
                    Vec3 cargoPos = BeltHelper.getVectorForOffset(controller, cargo.beltPosition);
                    getMoveControl().setWantedPosition(cargoPos.x, getY(), cargoPos.z, 1.0D);
                }
                return;
            }
            blockedRideTicks = 0;
            Vec3 footing = target.footing();
            if (footing != null && (atFooting(footing) || lastMountPosition != null)) {
                mountBelt(footing, target.landing());
            } else if (getNavigation().isDone() || getNavigation().isStuck()) {
                finishApproach(true);
            }
        }

        private void mountBelt(Vec3 footing, Vec3 landing) {
            BeltBlockEntity segment = availableBelt(target.segment());
            if (segment == null || !target.controller().equals(segment.getController())) {
                finishApproach(true);
                return;
            }
            if (lastMountPosition != null && position().distanceToSqr(lastMountPosition) < 0.000001D) {
                if (++blockedMountTicks >= 8) {
                    finishApproach(true);
                    return;
                }
            } else {
                blockedMountTicks = 0;
            }
            lastMountPosition = position();
            getNavigation().stop();
            double crossingHeight = Math.max(footing.y, landing.y);
            if (position().subtract(footing).horizontalDistanceSqr() > 0.000001D && getY() < crossingHeight - 0.001D) {
                guideTowards(new Vec3(footing.x, getY(), footing.z), MOUNT_SPEED);
            } else if (getY() < crossingHeight - 0.001D) {
                guideTowards(new Vec3(getX(), crossingHeight, getZ()), MOUNT_SPEED);
            } else if (position().subtract(landing).horizontalDistanceSqr() > 0.000001D) {
                guideTowards(new Vec3(landing.x, getY(), landing.z), MOUNT_SPEED);
            } else {
                // A downward collision reestablishes support after the guided climb.
                guideTowards(landing.add(0, -0.025D, 0), MOUNT_SPEED);
            }
        }

        private void recordRideProgress(boolean moved) {
            if (target == null) return;
            if (moved) blockedRideTicks = 0;
            else if (++blockedRideTicks >= 10) finishApproach(true);
        }

        private void finishApproach(boolean blocked) {
            if (blocked && target != null) {
                blockedController = target.controller();
                blockedUntil = level().getGameTime() + 30;
            }
            target = null;
            chasing = false;
            guidedMovement = null;
            getNavigation().stop();
        }

        @Override
        public void stop() {
            finishApproach(target != null && level().getGameTime() >= attemptEnds);
        }
    }

    private boolean clear(BlockPos pos) {
        return level().hasChunkAt(pos) && level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty();
    }

    private boolean atStand(BlockPos stand) {
        Vec3 center = Vec3.atBottomCenterOf(stand);
        return Math.abs(getY() - center.y) <= 0.7D
                && position().subtract(center).horizontalDistanceSqr() <= 0.25D;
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
                // На первом тике после спавна поиск пути ещё недоступен, пока слизень не коснулся пола.
                if (!onGround() || beltGoal.findTarget(true)) return;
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
            guidedMovement = step.lengthSqr() > CLIMB_SPEED * CLIMB_SPEED ? step.normalize().scale(CLIMB_SPEED) : step;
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
            guidedMovement = null;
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

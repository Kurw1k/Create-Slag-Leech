package org.kurw1k.create_slag_leech.base;

import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.kinetics.base.AbstractEncasedShaftBlock;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltHelper;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;
import org.kurw1k.create_slag_leech.entity.SoundEvents;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;

public final class BeltJamBehaviour extends BlockEntityBehaviour {
    public static final int JAM_TICKS = 20 * 60 * 5;
    private static final int SPARK_INTERVAL = 20;
    private static final BehaviourType<BeltJamBehaviour> TYPE = new BehaviourType<>("Slag Leech Belt Jam");
    private static final String DEADLINE_KEY = "SlagLeechJamUntil";
    private static final String PULLEY_KEY = "SlagLeechJamPulley";
    private static final String CAPTIVE_KEY = "SlagLeechJamCaptive";

    private final BeltBlockEntity belt;
    private long deadline;
    private BlockPos jamPulley;
    private CompoundTag captive;
    private long nextReleaseAttempt;
    private volatile BlockPos clientJamPulley;

    public BeltJamBehaviour(BeltBlockEntity belt) {
        super(belt);
        this.belt = belt;
    }

    @Override
    public BehaviourType<BeltJamBehaviour> getType() {
        return TYPE;
    }

    private static BeltJamBehaviour get(BeltBlockEntity segment) {
        if (segment == null || !segment.hasLevel() || segment.isRemoved()) return null;
        BeltBlockEntity controller = segment.isController() ? segment : segment.getControllerBE();
        return controller != null && controller.isController() && !controller.isRemoved()
                ? BlockEntityBehaviour.get(controller, TYPE) : null;
    }

    private BlockPos activePulley(Level level) {
        if (level.isClientSide) return clientJamPulley;
        if (captive == null && (deadline == 0 || level.getGameTime() >= deadline)) return null;
        // Older saves only recorded the deadline.
        return jamPulley != null ? jamPulley : belt.getBlockPos();
    }

    public static boolean isJammed(BeltBlockEntity segment) {
        BeltJamBehaviour jam = get(segment);
        return jam != null && jam.activePulley(segment.getLevel()) != null;
    }

    public static boolean tryCapture(BeltBlockEntity segment, SlagLeechEntity leech) {
        if (segment == null || !(segment.getLevel() instanceof ServerLevel level) || leech.level() != level
                || !leech.isAlive() || leech.isPassenger() || leech.isVehicle() || segment.covered
                || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                || !BeltBlock.canTransportObjects(segment.getBlockState()) || segment.getBeltMovementSpeed() == 0) return false;
        BeltJamBehaviour jam = get(segment);
        if (jam == null || jam.activePulley(level) != null) return false;

        jam.jamPulley = jam.findNearestPulley(level, segment);
        jam.captive = leech.saveWithoutId(new CompoundTag());
        jam.deadline = level.getGameTime() + JAM_TICKS;
        leech.discard();
        jam.belt.notifyUpdate();
        level.playSound(null, jam.jamPulley, SoundEvents.CONVEYOR_JAM.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        sparks(level, jam.jamPulley, 20);
        return true;
    }

    private BlockPos findNearestPulley(Level level, BeltBlockEntity segment) {
        for (int distance = 0; distance < belt.beltLength; distance++) {
            BlockPos before = pulleyAt(level, segment.index - distance);
            if (before != null) return before;
            if (distance == 0) continue;
            BlockPos after = pulleyAt(level, segment.index + distance);
            if (after != null) return after;
        }
        return segment.getBlockPos();
    }

    private BlockPos pulleyAt(Level level, int index) {
        if (index < 0 || index >= belt.beltLength) return null;
        BlockPos pos = BeltHelper.getPositionForOffset(belt, index);
        if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof BeltBlockEntity segment)
                || !belt.getBlockPos().equals(segment.getController()) || !segment.hasPulley()) return null;
        return pos;
    }

    public static boolean tryRepair(Player player, BlockPos pos) {
        Level level = player.level();
        if (level.getBlockEntity(pos) instanceof BeltBlockEntity segment) return repairAt(player, segment);

        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof IRotate shaft)
                || !(shaft instanceof ShaftBlock || shaft instanceof AbstractEncasedShaftBlock)) return false;
        for (Direction side : Direction.values()) {
            if (!shaft.hasShaftTowards(level, pos, state, side)) continue;
            BlockPos pulleyPos = pos.relative(side);
            if (!level.hasChunkAt(pulleyPos) || !(level.getBlockEntity(pulleyPos) instanceof BeltBlockEntity pulley)
                    || !(pulley.getBlockState().getBlock() instanceof IRotate beltBlock)
                    || !beltBlock.hasShaftTowards(level, pulleyPos, pulley.getBlockState(), side.getOpposite())) continue;
            if (repairAt(player, pulley)) return true;
        }
        return false;
    }

    private static boolean repairAt(Player player, BeltBlockEntity segment) {
        Level level = player.level();
        BlockPos pos = segment.getBlockPos();
        BeltJamBehaviour jam = get(segment);
        if (jam == null || !pos.equals(jam.activePulley(level)) || !level.mayInteract(player, pos)) return false;
        if (level instanceof ServerLevel server && jam.releaseCaptive(server, pos)) {
            jam.clearJam();
            AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos);
        }
        return true;
    }

    private boolean releaseCaptive(ServerLevel level, BlockPos origin) {
        return captive == null || spawnCaptive(level, origin, captive);
    }

    static boolean spawnCaptive(ServerLevel level, BlockPos origin, CompoundTag saved) {
        SlagLeechEntity leech = ModEntityTypes.SLAG_LEECH.get().create(level);
        if (leech == null) return false;
        leech.load(saved);
        if (level.getEntity(leech.getUUID()) instanceof SlagLeechEntity existing && existing.isAlive()) return true;
        leech.setDeltaMovement(Vec3.ZERO);
        leech.resetFallDistance();
        leech.onReleasedFromBelt();
        for (int radius = 1; radius <= 2; radius++) {
            for (BlockPos pos : BlockPos.withinManhattan(origin, radius, 1, radius)) {
                if (pos.distManhattan(origin) != radius || pos.getX() == origin.getX() && pos.getZ() == origin.getZ()
                        || !level.hasChunkAt(pos) || level.getBlockState(pos.below()).getBlock() instanceof BeltBlock) continue;
                if (spawnAt(level, leech, pos, true)) return true;
            }
        }
        return spawnAt(level, leech, origin.above(), false);
    }

    private static boolean spawnAt(ServerLevel level, SlagLeechEntity leech, BlockPos pos, boolean needsFloor) {
        if (!level.hasChunkAt(pos) || !level.getFluidState(pos).isEmpty()) return false;
        double floor = WalkNodeEvaluator.getFloorLevel(level, pos);
        if (needsFloor && floor <= pos.getY() - 1) return false;
        leech.setPos(Vec3.atBottomCenterOf(pos).add(0, floor > pos.getY() - 1 ? floor - pos.getY() : 0, 0));
        return level.noCollision(leech) && level.addFreshEntity(leech);
    }

    private void clearJam() {
        deadline = 0;
        jamPulley = null;
        captive = null;
        nextReleaseAttempt = 0;
        belt.notifyUpdate();
    }

    private static void sparks(ServerLevel level, BlockPos pos, int count) {
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.04, pos.getZ() + 0.5,
                count, 0.24, 0.05, 0.24, 0.19);
    }

    @Override
    public void tick() {
        if (deadline == 0 || !(getWorld() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        BlockPos pos = activePulley(level);
        if (!belt.isController()) {
            destroy();
            belt.notifyUpdate();
            return;
        }
        if (now >= deadline && now >= nextReleaseAttempt) {
            if (releaseCaptive(level, pos == null ? belt.getBlockPos() : pos)) {
                clearJam();
                return;
            }
            nextReleaseAttempt = now + 20;
        }
        if (pos != null && (deadline - now) % SPARK_INTERVAL == 0 && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof BeltBlockEntity segment && get(segment) == this) {
            sparks(level, pos, 8);
        }
    }

    public static void onBeltRemoved(BeltBlockEntity segment) {
        BeltJamBehaviour jam = get(segment);
        if (jam != null) jam.destroy();
    }

    @Override
    public void destroy() {
        if (!(getWorld() instanceof ServerLevel level)) return;
        if (captive != null) {
            BeltCaptiveRecovery.queue(level, jamPulley == null ? belt.getBlockPos() : jamPulley, captive);
            captive = null;
        }
        jamPulley = null;
        deadline = 0;
        nextReleaseAttempt = 0;
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (!belt.isController()) return;
        if (clientPacket) {
            BlockPos pos = activePulley(belt.getLevel());
            if (pos != null) tag.putLong(PULLEY_KEY, pos.asLong());
        } else if (deadline != 0) {
            tag.putLong(DEADLINE_KEY, deadline);
            if (jamPulley != null) tag.putLong(PULLEY_KEY, jamPulley.asLong());
            if (captive != null) tag.put(CAPTIVE_KEY, captive.copy());
        }
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        BlockPos pos = tag.contains(PULLEY_KEY, Tag.TAG_LONG) ? BlockPos.of(tag.getLong(PULLEY_KEY)) : null;
        if (clientPacket) {
            clientJamPulley = pos;
        } else {
            deadline = tag.getLong(DEADLINE_KEY);
            jamPulley = pos;
            captive = tag.contains(CAPTIVE_KEY, Tag.TAG_COMPOUND) ? tag.getCompound(CAPTIVE_KEY).copy() : null;
            nextReleaseAttempt = 0;
        }
    }
}

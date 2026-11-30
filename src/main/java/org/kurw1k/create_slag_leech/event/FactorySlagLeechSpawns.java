package org.kurw1k.create_slag_leech.event;

import com.simibubi.create.Create;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = CreateSlagLeech.MOD_ID)
public final class FactorySlagLeechSpawns {
    private static final String DATA_ID = CreateSlagLeech.MOD_ID + "_factory_spawns";
    private static final SavedData.Factory<FactoryHistory> FACTORY = new SavedData.Factory<>(FactoryHistory::new, FactoryHistory::load);
    private static final int SAMPLE_INTERVAL = 20;
    private static final int PLAYERS_PER_SAMPLE = 8;
    private static final int CHUNK_RADIUS = 3;
    private static final int CHUNK_GRID_WIDTH = CHUNK_RADIUS * 2 + 1;
    private static final int CHUNK_GRID_SIZE = CHUNK_GRID_WIDTH * CHUNK_GRID_WIDTH;
    private static final int MIN_MECHANICS = 12;
    private static final int MAX_MECHANIC_ANCHORS = 24;
    private static final int FIRST_ATTEMPT_AGE = 12_000;
    private static final int MINUTE = 1_200;
    private static final int SITE_COLUMNS = 12;
    private static final int SITE_RADIUS = 6;
    private static final int MIN_PLAYER_DISTANCE = 12;
    private static final int MAX_PLAYER_DISTANCE = 64;
    private static final int LOCAL_CAP = 3;
    private static final int LOCAL_RADIUS = 32;

    private FactorySlagLeechSpawns() {}

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.players().isEmpty()
                || !level.tickRateManager().runsNormally()) return;
        long now = level.getGameTime();
        if (now % SAMPLE_INTERVAL != Math.floorMod(level.dimension().location().hashCode(), SAMPLE_INTERVAL)) return;

        FactoryHistory history = level.getDataStorage().computeIfAbsent(FACTORY, DATA_ID);
        var players = level.players();
        boolean maySpawn = level.getDifficulty() != Difficulty.PEACEFUL
                && level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
        var sampled = new LongOpenHashSet(PLAYERS_PER_SAMPLE);
        for (int i = 0; i < Math.min(players.size(), PLAYERS_PER_SAMPLE); i++) {
            if (history.nextPlayer >= players.size()) {
                history.nextPlayer = 0;
                history.chunkCycle = (history.chunkCycle + 1) % CHUNK_GRID_SIZE;
            }
            var player = players.get(history.nextPlayer++);
            if (!isActivePlayer(player)) continue;

            // The stride is coprime to 49: stationary players eventually cover the whole grid.
            int phase = Math.floorMod(player.getUUID().hashCode(), CHUNK_GRID_SIZE);
            int offset = (phase + history.chunkCycle * 13) % CHUNK_GRID_SIZE;
            ChunkPos center = player.chunkPosition();
            int x = center.x + offset % CHUNK_GRID_WIDTH - CHUNK_RADIUS;
            int z = center.z + offset / CHUNK_GRID_WIDTH - CHUNK_RADIUS;
            long key = ChunkPos.asLong(x, z);
            if (!sampled.add(key)) continue;
            ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(key);
            if (holder == null) continue;
            // The block-ticking future completes after pending block entities are materialized.
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk == null) continue;

            List<BlockPos> mechanics = mechanicPositions(chunk.getBlockEntities().values());
            history.observe(key, mechanics.size(), now);
            if (maySpawn && holder.getEntityTickingChunkFuture().getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).isSuccess()
                    && level.areEntitiesLoaded(key) && history.beginAttempt(key, now)) {
                trySpawn(level, chunk.getPos(), mechanics);
            }
        }
    }

    static List<BlockPos> mechanicPositions(Iterable<BlockEntity> blockEntities) {
        List<BlockPos> positions = new ArrayList<>();
        for (BlockEntity blockEntity : blockEntities) {
            if (blockEntity.isRemoved()) continue;
            boolean mechanism = blockEntity instanceof BeltBlockEntity belt ? belt.isController()
                    : blockEntity instanceof KineticBlockEntity || blockEntity instanceof BasinBlockEntity
                    || blockEntity instanceof DepotBlockEntity;
            if (mechanism && Create.ID.equals(BuiltInRegistries.BLOCK.getKey(blockEntity.getBlockState().getBlock()).getNamespace())) {
                positions.add(blockEntity.getBlockPos());
                if (positions.size() == MAX_MECHANIC_ANCHORS) break;
            }
        }
        return positions;
    }

    private static boolean isActivePlayer(Entity player) {
        return player.isAlive() && !player.isSpectator();
    }

    private static void trySpawn(ServerLevel level, ChunkPos chunk, List<BlockPos> mechanics) {
        var random = level.getRandom();
        for (int i = 0; i < SITE_COLUMNS; i++) {
            BlockPos anchor = mechanics.get(random.nextInt(mechanics.size()));
            // Keep even the collision scan's one-block margin inside the sampled, loaded chunk.
            int x = Mth.clamp(anchor.getX() + random.nextIntBetweenInclusive(-SITE_RADIUS, SITE_RADIUS),
                    chunk.getMinBlockX() + 1, chunk.getMaxBlockX() - 1);
            int z = Mth.clamp(anchor.getZ() + random.nextIntBetweenInclusive(-SITE_RADIUS, SITE_RADIUS),
                    chunk.getMinBlockZ() + 1, chunk.getMaxBlockZ() - 1);
            for (int dy = 2; dy >= -4; dy--) {
                BlockPos site = new BlockPos(x, anchor.getY() + dy, z);
                if (trySpawnAt(level, site, level.players()) != null) return;
            }
        }
    }

    static SlagLeechEntity trySpawnAt(ServerLevel level, BlockPos site, Iterable<? extends Player> players) {
        if (!isClearSpawnSite(level, site)) return null;
        Vec3 at = Vec3.atBottomCenterOf(site);
        boolean playerInRange = false;
        for (Player player : players) {
            if (!isActivePlayer(player)) continue;
            double distance = player.distanceToSqr(at);
            if (distance < MIN_PLAYER_DISTANCE * MIN_PLAYER_DISTANCE) return null;
            if (distance <= MAX_PLAYER_DISTANCE * MAX_PLAYER_DISTANCE) playerInRange = true;
        }
        if (!playerInRange || isLocalCapReached(level, at)) return null;
        SlagLeechEntity leech = ModEntityTypes.SLAG_LEECH.get().create(level);
        if (leech == null) return null;
        leech.moveTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360.0F, 0.0F);
        // This is factory-driven rather than a biome spawn: no darkness requirement.
        if (!EventHooks.checkSpawnPosition(leech, level, MobSpawnType.NATURAL)) return null;
        EventHooks.finalizeMobSpawn(leech, level, level.getCurrentDifficultyAt(site), MobSpawnType.NATURAL, null);
        return !leech.isSpawnCancelled() && level.addFreshEntity(leech) ? leech : null;
    }

    static boolean isClearSpawnSite(ServerLevel level, BlockPos site) {
        if (level.isOutsideBuildHeight(site) || site.getY() == level.getMinBuildHeight()) return false;
        ChunkPos chunkPos = new ChunkPos(site);
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
        if (chunk == null) return false;
        var type = ModEntityTypes.SLAG_LEECH.get();
        BlockPos below = site.below();
        var support = chunk.getBlockState(below);
        if (!support.isFaceSturdy(level, below, Direction.UP) || type.isBlockDangerous(support)) return false;
        var feet = chunk.getBlockState(site);
        if (!feet.getFluidState().isEmpty() || type.isBlockDangerous(feet)) return false;
        Vec3 at = Vec3.atBottomCenterOf(site);
        AABB box = type.getSpawnAABB(at.x, at.y, at.z);
        return level.getWorldBorder().isWithinBounds(box) && level.noCollision(box);
    }

    static boolean isLocalCapReached(ServerLevel level, Vec3 at) {
        List<SlagLeechEntity> nearby = new ArrayList<>(LOCAL_CAP);
        level.getEntities(ModEntityTypes.SLAG_LEECH.get(), new AABB(at, at).inflate(LOCAL_RADIUS),
                leech -> leech.isAlive() && leech.distanceToSqr(at) <= LOCAL_RADIUS * LOCAL_RADIUS, nearby, LOCAL_CAP);
        return nearby.size() >= LOCAL_CAP;
    }

    static final class FactoryHistory extends SavedData {
        private final Long2ObjectOpenHashMap<Age> ages = new Long2ObjectOpenHashMap<>();
        private int nextPlayer;
        private int chunkCycle;

        private record Age(long firstObserved, long lastAttempt) {}

        void observe(long chunk, int mechanics, long now) {
            if (mechanics < MIN_MECHANICS) {
                if (ages.remove(chunk) != null) setDirty();
            } else if (!ages.containsKey(chunk)) {
                ages.put(chunk, new Age(now, -1L));
                setDirty();
            }
        }

        boolean beginAttempt(long chunk, long now) {
            Age age = ages.get(chunk);
            if (age == null) return false;
            long ticks = now - age.firstObserved();
            if (ticks < FIRST_ATTEMPT_AGE) return false;
            // At 10/20/30/40/50 minutes, the minimum interval drops to 5/4/3/2/1 minutes.
            long interval = (5 - Math.min(4, (ticks - FIRST_ATTEMPT_AGE) / FIRST_ATTEMPT_AGE)) * MINUTE;
            if (age.lastAttempt() >= 0 && now - age.lastAttempt() < interval) return false;
            ages.put(chunk, new Age(age.firstObserved(), now));
            setDirty();
            return true;
        }

        static FactoryHistory load(CompoundTag tag, HolderLookup.Provider registries) {
            FactoryHistory history = new FactoryHistory();
            for (Tag raw : tag.getList("Factories", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) raw;
                if (entry.contains("Chunk", Tag.TAG_LONG) && entry.contains("FirstObserved", Tag.TAG_LONG)) {
                    history.ages.put(entry.getLong("Chunk"), new Age(entry.getLong("FirstObserved"),
                            entry.contains("LastAttempt", Tag.TAG_LONG) ? entry.getLong("LastAttempt") : -1L));
                }
            }
            return history;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag entries = new ListTag();
            for (var entry : ages.long2ObjectEntrySet()) {
                CompoundTag record = new CompoundTag();
                record.putLong("Chunk", entry.getLongKey());
                record.putLong("FirstObserved", entry.getValue().firstObserved());
                record.putLong("LastAttempt", entry.getValue().lastAttempt());
                entries.add(record);
            }
            tag.put("Factories", entries);
            return tag;
        }
    }
}

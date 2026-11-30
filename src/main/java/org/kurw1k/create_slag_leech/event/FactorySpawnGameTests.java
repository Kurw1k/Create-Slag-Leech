package org.kurw1k.create_slag_leech.event;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.logistics.tableCloth.TableClothBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;
import org.kurw1k.create_slag_leech.index.ModBlocks;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@GameTestHolder(CreateSlagLeech.MOD_ID)
@PrefixGameTestTemplate(false)
public class FactorySpawnGameTests {
    private static final String FLOOR = "compression_cup_floor";

    @GameTest(template = FLOOR)
    public static void factoryNeedsTwelveMechanismsInOneChunk(GameTestHelper helper) {
        long chunk = ChunkPos.asLong(0, 0);
        long neighbor = ChunkPos.asLong(1, 0);
        var history = new FactorySlagLeechSpawns.FactoryHistory();
        // Unplaced fixtures use the same block-entity classes as the world scan without involving other tests.
        List<BlockEntity> fixtures = new ArrayList<>();
        var press = AllBlocks.MECHANICAL_PRESS.get();
        for (int x = 0; x < 10; x++) {
            fixtures.add(press.newBlockEntity(new BlockPos(x, 2, 0), press.defaultBlockState()));
        }
        var basin = AllBlocks.BASIN.get();
        fixtures.add(basin.newBlockEntity(new BlockPos(10, 2, 0), basin.defaultBlockState()));
        var belt = AllBlocks.BELT.get();
        var controllerPos = new BlockPos(11, 2, 0);
        var segment = (BeltBlockEntity) belt.newBlockEntity(new BlockPos(12, 2, 0), belt.defaultBlockState());
        segment.setController(controllerPos);
        fixtures.add(segment);
        var cloth = AllBlocks.ANDESITE_TABLE_CLOTH.get();
        fixtures.add(cloth.newBlockEntity(new BlockPos(13, 2, 0), cloth.defaultBlockState().setValue(TableClothBlock.HAS_BE, true)));
        var slagShaft = ModBlocks.SLAG_ENCASED_SHAFT.get();
        fixtures.add(slagShaft.newBlockEntity(new BlockPos(14, 2, 0), slagShaft.defaultBlockState()));

        int count = FactorySlagLeechSpawns.mechanicPositions(fixtures).size();
        helper.assertTrue(count == 11, "Decorative Create blocks, non-controller belts, and non-Create kinetics must not count");
        history.observe(chunk, count, 10);
        history.observe(neighbor, 1, 10);
        helper.assertFalse(history.beginAttempt(chunk, 30_000), "A neighboring mechanism cannot meet this chunk's threshold");

        var controller = (BeltBlockEntity) belt.newBlockEntity(controllerPos, belt.defaultBlockState());
        controller.setController(controllerPos);
        fixtures.add(controller);
        count = FactorySlagLeechSpawns.mechanicPositions(fixtures).size();
        helper.assertTrue(count == 12, "The controller must count as exactly one mechanism");
        history.observe(chunk, count, 30_000);
        helper.assertFalse(history.beginAttempt(chunk, 41_999), "Eleven mechanisms must not have started the age clock");
        helper.assertTrue(history.beginAttempt(chunk, 42_000), "The twelfth mechanism must start a ten-minute grace period");
        helper.succeed();
    }

    @GameTest(template = FLOOR)
    public static void factoryAgeAndCadenceSurviveSaveAndReset(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        long chunk = ChunkPos.asLong(-19, 85);
        long first = 800;
        var history = new FactorySlagLeechSpawns.FactoryHistory();
        history.observe(chunk, 12, first);
        helper.assertTrue(history.isDirty(), "The first observation must mark the history for saving");
        history.observe(chunk, 12, first + 6_000);
        history = FactorySlagLeechSpawns.FactoryHistory.load(history.save(new CompoundTag(), registries), registries);
        helper.assertFalse(history.beginAttempt(chunk, first + 11_999), "Reloading must not shorten the grace period");
        helper.assertTrue(history.beginAttempt(chunk, first + 12_000), "Reloading must retain the first observation, not the latest one");
        history = FactorySlagLeechSpawns.FactoryHistory.load(history.save(new CompoundTag(), registries), registries);
        helper.assertFalse(history.beginAttempt(chunk, first + 17_999), "Reloading must not bypass the initial five-minute cooldown");
        helper.assertTrue(history.beginAttempt(chunk, first + 18_000), "The early attempt interval must be five minutes");
        helper.assertTrue(history.beginAttempt(chunk, first + 24_000), "A factory is eligible for another attempt at twenty minutes");
        helper.assertFalse(history.beginAttempt(chunk, first + 28_799), "The next attempt is not yet due at the faster cadence");
        helper.assertTrue(history.beginAttempt(chunk, first + 28_800), "At twenty minutes the interval must shorten to four minutes");
        helper.assertTrue(history.beginAttempt(chunk, first + 240_000), "A much older factory remains eligible");
        helper.assertFalse(history.beginAttempt(chunk, first + 241_199), "Even very old factories must wait at least a minute");
        helper.assertTrue(history.beginAttempt(chunk, first + 241_200), "The interval must stop shrinking at one minute");

        history.setDirty(false);
        long rebuild = first + 242_000;
        history.observe(chunk, 11, rebuild - 1);
        helper.assertTrue(history.isDirty(), "An observed reset must be saved");
        history = FactorySlagLeechSpawns.FactoryHistory.load(history.save(new CompoundTag(), registries), registries);
        helper.assertFalse(history.beginAttempt(chunk, rebuild), "A factory observed below the threshold must no longer be recorded");
        history.observe(chunk, 12, rebuild);
        helper.assertFalse(history.beginAttempt(chunk, rebuild + 11_999), "A rebuilt factory must repeat the entire grace period");
        helper.assertTrue(history.beginAttempt(chunk, rebuild + 12_000), "The rebuilt factory must become eligible again");
        helper.succeed();
    }

    @GameTest(template = FLOOR)
    public static void factoryCapCountsOnlyLiveNearbyLeeches(GameTestHelper helper) {
        var level = helper.getLevel();
        // Keep every fixture in a single loaded chunk, above leeches from neighboring tests.
        var chunk = new ChunkPos(helper.absolutePos(new BlockPos(3, 2, 3)));
        Vec3 center = new Vec3(chunk.getMinBlockX() + 8.5, helper.absolutePos(BlockPos.ZERO).getY() + 66, chunk.getMinBlockZ() + 8.5);
        List<SlagLeechEntity> leeches = new ArrayList<>();
        try {
            addLeech(helper, leeches, center.add(-1, 0, 0));
            addLeech(helper, leeches, center.add(1, 0, 0));
            addLeech(helper, leeches, center.add(7, 31.5, 0));
            helper.assertFalse(FactorySlagLeechSpawns.isLocalCapReached(level, center), "A distant third leech must not fill the local cap");
            var third = addLeech(helper, leeches, center.add(0, 0, 1));
            helper.assertTrue(FactorySlagLeechSpawns.isLocalCapReached(level, center), "Three live nearby leeches must fill the cap");
            third.setHealth(0);
            helper.assertFalse(FactorySlagLeechSpawns.isLocalCapReached(level, center), "A dying leech must stop counting against the cap");
        } finally {
            leeches.forEach(SlagLeechEntity::discard);
        }
        helper.succeed();
    }

    @GameTest(template = FLOOR)
    public static void factorySpawnSiteNeedsDrySupportAndSpace(GameTestHelper helper) {
        var level = helper.getLevel();
        var site = new BlockPos(3, 2, 3);
        var absolute = helper.absolutePos(site);
        helper.setBlock(site.below(), Blocks.STONE);
        helper.setBlock(site, Blocks.AIR);
        helper.assertTrue(FactorySlagLeechSpawns.isClearSpawnSite(level, absolute), "Clear air on a solid floor must be a valid site");
        helper.setBlock(site, Blocks.WATER);
        helper.assertFalse(FactorySlagLeechSpawns.isClearSpawnSite(level, absolute), "Reject a flooded site");
        helper.setBlock(site, Blocks.GLASS);
        helper.assertFalse(FactorySlagLeechSpawns.isClearSpawnSite(level, absolute), "Reject an obstructed site");
        helper.setBlock(site, Blocks.AIR);
        helper.setBlock(site.below(), Blocks.AIR);
        helper.assertFalse(FactorySlagLeechSpawns.isClearSpawnSite(level, absolute), "Reject a site without a solid floor");
        helper.succeed();
    }

    @GameTest(template = FLOOR)
    public static void readyFactoryCanSpawnNaturallyAndHonorsCancellation(GameTestHelper helper) {
        var level = helper.getLevel();
        var chunk = new ChunkPos(helper.absolutePos(new BlockPos(3, 2, 3)));
        // Use the test's loaded chunk, but work high above other GameTests and their leeches.
        BlockPos site = new BlockPos(chunk.getMinBlockX() + 8, helper.absolutePos(BlockPos.ZERO).getY() + 130, chunk.getMinBlockZ() + 8);
        Map<BlockPos, BlockState> previous = new HashMap<>();
        try {
            setFixtureBlock(helper, previous, site.below(), Blocks.STONE.defaultBlockState());
            setFixtureBlock(helper, previous, site, Blocks.AIR.defaultBlockState());
            var machinery = new ArrayList<BlockEntity>();
            for (int x = -2; x <= 1; x++) {
                for (int z = 2; z <= 4; z++) {
                    BlockPos pos = site.offset(x, 0, z);
                    setFixtureBlock(helper, previous, pos, AllBlocks.MECHANICAL_PRESS.getDefaultState());
                    machinery.add(level.getBlockEntity(pos));
                }
            }
            var history = new FactorySlagLeechSpawns.FactoryHistory();
            long key = chunk.toLong();
            history.observe(key, FactorySlagLeechSpawns.mechanicPositions(machinery).size(), 0);
            helper.assertTrue(history.beginAttempt(key, 12_000), "Twelve placed mechanisms must make the factory eligible after its grace period");

            // Exercise the candidate path without changing doMobSpawning or joining a player.
            Vec3 center = Vec3.atBottomCenterOf(site);
            helper.assertTrue(FactorySlagLeechSpawns.isClearSpawnSite(level, site), "The isolated fixture must provide a valid spawn site");
            helper.assertFalse(FactorySlagLeechSpawns.isLocalCapReached(level, center), "Other tests must not fill the fixture's local cap");
            var player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.moveTo(center.add(11, 0, 0));
            helper.assertTrue(FactorySlagLeechSpawns.trySpawnAt(level, site, List.of(player)) == null, "A player closer than twelve blocks must prevent this spawn");
            player.moveTo(center.add(32, 0, 0));

            var cancelled = new ArrayList<SlagLeechEntity>();
            Consumer<FinalizeSpawnEvent> deny = event -> {
                if (event.getEntity() instanceof SlagLeechEntity leech && leech.level() == level && leech.blockPosition().equals(site)) {
                    cancelled.add(leech);
                    event.setSpawnCancelled(true);
                }
            };
            NeoForge.EVENT_BUS.addListener(FinalizeSpawnEvent.class, deny);
            SlagLeechEntity denied = null;
            try {
                denied = FactorySlagLeechSpawns.trySpawnAt(level, site, List.of(player));
                helper.assertTrue(cancelled.size() == 1, "A valid attempt must fire the finalization event once");
                helper.assertTrue(denied == null && level.getEntity(cancelled.getFirst().getUUID()) == null,
                        "A cancelled finalization must prevent the factory spawn");
            } finally {
                NeoForge.EVENT_BUS.unregister(deny);
                if (denied != null) denied.discard();
            }

            SlagLeechEntity spawned = FactorySlagLeechSpawns.trySpawnAt(level, site, List.of(player));
            helper.assertTrue(spawned != null, "A valid site with an active player in range must spawn a leech");
            try {
                helper.assertTrue(spawned.getSpawnType() == MobSpawnType.NATURAL && level.getEntity(spawned.getUUID()) == spawned,
                        "The factory leech must be finalized as NATURAL and join the world");
            } finally {
                spawned.discard();
            }
        } finally {
            previous.forEach((pos, state) -> level.setBlockAndUpdate(pos, state));
        }
        helper.succeed();
    }

    private static void setFixtureBlock(GameTestHelper helper, Map<BlockPos, BlockState> previous, BlockPos pos, BlockState state) {
        var level = helper.getLevel();
        previous.put(pos, level.getBlockState(pos));
        level.setBlockAndUpdate(pos, state);
    }

    private static SlagLeechEntity addLeech(GameTestHelper helper, List<SlagLeechEntity> leeches, Vec3 at) {
        var level = helper.getLevel();
        var leech = ModEntityTypes.SLAG_LEECH.get().create(level);
        helper.assertTrue(leech != null, "The leech entity type must create a cap-test fixture");
        leech.moveTo(at);
        leeches.add(leech);
        helper.assertTrue(level.addFreshEntity(leech), "The test leech must join the level");
        return leech;
    }
}

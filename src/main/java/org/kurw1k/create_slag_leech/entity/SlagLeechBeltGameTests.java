package org.kurw1k.create_slag_leech.entity;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.base.BeltJamBehaviour;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;

@GameTestHolder(CreateSlagLeech.MOD_ID)
@PrefixGameTestTemplate(false)
public class SlagLeechBeltGameTests {
    private static final String FLOOR = "compression_cup_floor";
    // GameTest places the template's y=0 stone floor at helper-relative y=1.
    private static final int WALK_Y = 2;
    private static final BlockPos BELT_START = new BlockPos(1, WALK_Y, 2);
    private static final BlockPos BELT_END = new BlockPos(5, WALK_Y, 2);
    private static final BlockPos CHEST = new BlockPos(4, WALK_Y, 5);
    private static final float CARGO_START = 2.5F;
    private static final int CARGO_COUNT = 16;
    private static final int BELT_RPM = 4;
    private static final int NORMAL_BELT_RPM = 32;
    private static final int THEFT_COOLDOWN_TICKS = 100;
    private static final int JAM_TICKS = 6_000;
    private static final String DEADLINE_KEY = "SlagLeechJamUntil";
    private static final String PULLEY_KEY = "SlagLeechJamPulley";
    private static final String CAPTIVE_KEY = "SlagLeechJamCaptive";
    private static final BlockPos CONTACT_SEGMENT = BELT_END.west();
    private static final BlockPos CHASE_SEGMENT = BELT_START.east(2);
    private static final Component CAPTIVE_NAME = Component.literal("Belt Test Leech");
    private static final float CAPTIVE_HEALTH = 7.0F;

    @GameTest(template = FLOOR, timeoutTicks = 180)
    public static void reachableBeltBeatsChestWithoutJammingOrLosingCargo(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        ChestBlockEntity chest = placeStockedChest(helper);
        BeltCaptureLeech leech = new BeltCaptureLeech(helper, false);
        float[] remainderPosition = new float[1];

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> stockBelt(belt))
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt))
                // The chest is beside the spawn point; the belt requires a walk.
                .thenExecute(() -> spawnLeech(helper, leech, CHEST.west()))
                .thenWaitUntil(() -> awaitTheft(helper, belt, chest, leech, "the reachable belt"))
                .thenExecute(() -> {
                    helper.assertTrue(chest.getItem(0).is(Items.IRON_INGOT), "A reachable belt must beat the stocked chest");
                    helper.assertTrue(leech.stoleFromBeltTop, "The leech must stand on the belt when it takes the brass");
                    helper.assertTrue(leech.getDisplayedLoot(0).is(AllItems.BRASS_INGOT.get()), "The stolen loot must be brass from the belt");
                    helper.assertFalse(BeltJamBehaviour.isJammed(belt), "Belt theft must not jam the controller");
                })
                // Create applies its queued removal and replacement on the next inventory tick.
                .thenExecuteAfter(1, () -> remainderPosition[0] = assertConservedRemainder(helper, belt, leech).beltPosition)
                .thenWaitUntil(() -> {
                    helper.assertFalse(BeltJamBehaviour.isJammed(belt), "The belt must stay unjammed after theft");
                    helper.assertTrue(assertConservedRemainder(helper, belt, leech).beltPosition != remainderPosition[0],
                            "The remaining cargo must keep moving after theft");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void leechWalksOntoLoadedBeltAt32Rpm(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper, NORMAL_BELT_RPM);
        BeltCaptureLeech leech = newNavigatingLeech(helper);
        BlockPos spawn = CHASE_SEGMENT.south(2);

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt, NORMAL_BELT_RPM))
                .thenExecute(() -> stockBelt(belt, upstreamOffset(belt)))
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt, AllItems.BRASS_INGOT.get()))
                .thenExecute(() -> spawnLeech(helper, leech, spawn))
                .thenWaitUntil(() -> awaitLoot(helper, belt, leech, AllItems.BRASS_INGOT.get()))
                .thenExecute(() -> assertNormalBeltTheft(helper, belt, leech))
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 120)
    public static void leechStealsReplacementCargoAfterAStackSwapDuringApproach(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper, NORMAL_BELT_RPM);
        BeltCaptureLeech leech = newNavigatingLeech(helper);
        BlockPos spawn = CHASE_SEGMENT.south(3);
        Item replacement = AllItems.ANDESITE_ALLOY.get();
        double spawnZ = Vec3.atBottomCenterOf(helper.absolutePos(spawn)).z;

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt, NORMAL_BELT_RPM))
                .thenExecute(() -> stockBelt(belt))
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt, AllItems.BRASS_INGOT.get()))
                .thenExecute(() -> spawnLeech(helper, leech, spawn))
                .thenWaitUntil(() -> helper.assertTrue(leech.onGround() && leech.getZ() < spawnZ - 0.25D,
                        "Waiting for the leech to walk toward the original moving cargo"))
                .thenExecute(() -> {
                    helper.assertTrue(leech.getY() == helper.absolutePos(spawn).getY() && leech.getStolenItemCount() == 0,
                            "The first stack must be replaced while the leech is still approaching on the floor");
                    var original = onlyCargo(helper, belt);
                    helper.assertTrue(original.stack.getCount() == CARGO_COUNT && original.beltPosition != original.prevBeltPosition,
                            "The original brass must be intact and moving when replaced");
                    // Create applies both queued operations in the same tick, with no empty or stopped belt in between.
                    belt.getInventory().applyToEachWithin(original.beltPosition, 0.01F,
                            candidate -> candidate == original ? TransportedResult.removeItem() : TransportedResult.doNothing());
                    stockBelt(belt, upstreamOffset(belt), replacement);
                })
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt, replacement))
                .thenWaitUntil(() -> awaitLoot(helper, belt, leech, replacement))
                .thenExecute(() -> {
                    assertNormalBeltTheft(helper, belt, leech);
                    helper.assertTrue(leech.getDisplayedLoot(1).isEmpty(), "The leech must steal only the replacement cargo");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 240)
    public static void leechApproachesLoadedBeltDuringCooldownAfterChestTheft(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper, NORMAL_BELT_RPM);
        ChestBlockEntity chest = placeStockedChest(helper);
        BeltCaptureLeech leech = newNavigatingLeech(helper);
        long[] chestTheftTick = {-1L};
        double[] chestTheftZ = new double[1];
        // Keep cargo flowing through the cooldown; every stack still moves and exits under Create's own ticks.
        helper.onEachTick(() -> {
            if (chestTheftTick[0] >= 0 && (helper.getTick() - chestTheftTick[0]) % 16 == 0) {
                stockBelt(belt, upstreamOffset(belt));
            }
        });

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt, NORMAL_BELT_RPM))
                .thenExecute(() -> spawnLeech(helper, leech, CHEST.west()))
                .thenWaitUntil(() -> awaitTheft(helper, belt, chest, leech, "the chest beside an empty belt"))
                .thenExecute(() -> {
                    helper.assertTrue(chest.getItem(0).isEmpty() && leech.getStolenItemCount() == 1
                                    && leech.getDisplayedLoot(0).is(Items.IRON_INGOT),
                            "The leech must first steal the chest's only iron ingot");
                    chestTheftTick[0] = helper.getTick();
                    chestTheftZ[0] = leech.getZ();
                    stockBelt(belt, upstreamOffset(belt));
                })
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt, AllItems.BRASS_INGOT.get()))
                .thenExecuteAfter(THEFT_COOLDOWN_TICKS / 2, () -> {
                    helper.assertTrue(leech.getZ() < chestTheftZ[0] - 0.75D,
                            "The leech must leave the chest and approach the belt before theft is ready again; leech="
                                    + helper.relativeVec(leech.position()));
                    helper.assertTrue(leech.getStolenItemCount() == 1 && leech.getDisplayedLoot(0).is(Items.IRON_INGOT),
                            "Approaching a loaded belt must not bypass the theft cooldown");
                })
                .thenWaitUntil(() -> awaitLoot(helper, belt, leech, AllItems.BRASS_INGOT.get()))
                .thenExecute(() -> {
                    assertNormalBeltTheft(helper, belt, leech);
                    helper.assertTrue(helper.getTick() - chestTheftTick[0] >= THEFT_COOLDOWN_TICKS,
                            "Belt theft must wait for the entire cooldown after chest theft");
                    helper.assertTrue(leech.getDisplayedLoot(1).is(Items.IRON_INGOT),
                            "The leech must retain the iron previously stolen from the chest");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void emptyPoweredBeltDoesNotCarryOrRollForCapture(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        BeltCaptureLeech leech = new BeltCaptureLeech(helper, true);
        leech.preventWalking();
        Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(CONTACT_SEGMENT));

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> spawnOnBelt(helper, leech))
                .thenWaitUntil(() -> assertBeltContact(helper, belt, leech))
                .thenExecuteFor(25, () -> {
                    helper.assertTrue(belt.getInventory().getTransportedItems().isEmpty(), "The belt must be empty");
                    assertNotCarried(helper, belt, leech, start, 0);
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void activeChaseCarriesLeechBeforeCapturingIt(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        BeltCaptureLeech leech = new BeltCaptureLeech(helper, false);
        leech.preventWalking();

        startChase(helper, belt, leech)
                .thenExecute(() -> leech.capture = true)
                .thenWaitUntil(() -> helper.assertTrue(BeltJamBehaviour.isJammed(belt),
                        "Waiting for a successful capture roll during belt chase; rolls=" + leech.captureRolls))
                .thenExecute(() -> {
                    helper.assertTrue(leech.captureRolls >= 2, "Capture must follow the rejected roll that allowed carrying");
                    assertHeldLeech(helper, leech);
                    helper.assertTrue(onlyCargo(helper, belt).stack.getCount() == CARGO_COUNT,
                            "Capture before the leech reaches the cargo must preserve the full stack");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void disappearingCargoStopsCarryingAndCaptureRolls(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        BeltCaptureLeech leech = new BeltCaptureLeech(helper, false);
        leech.preventWalking();
        Vec3[] lastPosition = new Vec3[1];
        int[] previousRolls = new int[1];

        startChase(helper, belt, leech)
                .thenExecute(() -> {
                    var cargo = onlyCargo(helper, belt);
                    belt.getInventory().applyToEachWithin(cargo.beltPosition, 0.01F,
                            candidate -> candidate == cargo ? TransportedResult.removeItem() : TransportedResult.doNothing());
                    lastPosition[0] = leech.position();
                    previousRolls[0] = leech.captureRolls;
                    leech.capture = true;
                })
                .thenWaitUntil(() -> helper.assertTrue(belt.getInventory().getTransportedItems().isEmpty(),
                        "Waiting for Create to apply the queued cargo removal"))
                .thenExecuteFor(25, () -> {
                    assertBeltContact(helper, belt, leech);
                    assertNotCarried(helper, belt, leech, lastPosition[0], previousRolls[0]);
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = JAM_TICKS + 180)
    public static void captureStopsCargoForFiveMinutesAndThenReleasesLeech(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        SlagLeechEntity captive = newCaptive(helper);
        float[] frozenPosition = new float[1];

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> stockBelt(belt))
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt))
                .thenExecute(() -> {
                    captureFixture(helper, captive);
                    frozenPosition[0] = onlyCargo(helper, belt).beltPosition;
                    CompoundTag saved = belt.saveWithoutMetadata(helper.getLevel().registryAccess());
                    helper.assertTrue(saved.getLong(DEADLINE_KEY) == helper.getLevel().getGameTime() + JAM_TICKS,
                            "The original deadline must be exactly five minutes after capture");
                })
                .thenExecuteFor(JAM_TICKS, () -> {
                    helper.assertTrue(BeltJamBehaviour.isJammed(belt), "The belt must stay jammed until the five-minute deadline");
                    helper.assertTrue(Math.abs(belt.getSpeed()) == BELT_RPM, "A jam must not cut kinetic power");
                    helper.assertTrue(onlyCargo(helper, belt).beltPosition == frozenPosition[0], "Cargo moved during the jam");
                    helper.assertTrue(helper.getLevel().getEntity(captive.getUUID()) == null, "A captive must not stay live in the world");
                })
                .thenExecute(() -> helper.assertFalse(BeltJamBehaviour.isJammed(belt), "The jam must expire after 6,000 ticks"))
                .thenWaitUntil(() -> {
                    assertReleasedLeech(helper, captive);
                    var cargo = onlyCargo(helper, belt);
                    helper.assertTrue(cargo.stack.getCount() == CARGO_COUNT && cargo.beltPosition != frozenPosition[0],
                            "The full cargo stack must resume moving after expiry");
                    helper.assertTrue(helper.getEntities(EntityType.ITEM).isEmpty(), "The jam must not drop cargo");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void onlyTheJamPulleyOrItsAlignedShaftReleasesCaptive(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        var shaft = AllBlocks.SHAFT.getDefaultState();
        var aligned = shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        BlockPos repairShaft = BELT_END.south();
        helper.setBlock(repairShaft, aligned);
        helper.setBlock(BELT_START.south(), aligned);
        helper.setBlock(BELT_END.north(), shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var wrench = new ItemStack(AllItems.WRENCH.get());
        SlagLeechEntity captive = newCaptive(helper);
        SlagLeechEntity nextCaptive = newCaptive(helper);
        long[] deadline = new long[1];
        float[] frozenPosition = new float[1];

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> {
                    captureFixture(helper, captive);
                    deadline[0] = belt.saveWithoutMetadata(helper.getLevel().registryAccess()).getLong(DEADLINE_KEY);
                    helper.assertTrue(BeltJamBehaviour.isJammed(helper.getBlockEntity(CONTACT_SEGMENT)),
                            "A capture must jam other segments as well as the controller");
                    assertHeldLeech(helper, captive);
                    stockBelt(belt);
                })
                .thenWaitUntil(() -> frozenPosition[0] = onlyCargo(helper, belt).beltPosition)
                .thenExecuteAfter(20, () -> {
                    var level = helper.getLevel();
                    var registries = level.registryAccess();
                    var pos = belt.getBlockPos();
                    CompoundTag saved = belt.saveWithFullMetadata(registries);
                    BlockPos pulley = helper.absolutePos(BELT_END);
                    helper.assertTrue(deadline[0] > level.getGameTime() && saved.getLong(DEADLINE_KEY) == deadline[0],
                            "The belt must save its original deadline");
                    helper.assertTrue(saved.contains(PULLEY_KEY) && BlockPos.of(saved.getLong(PULLEY_KEY)).equals(pulley),
                            "The nearest pulley to the capture is the far end, not the controller");
                    helper.assertTrue(saved.contains(CAPTIVE_KEY, Tag.TAG_COMPOUND) && !saved.getCompound(CAPTIVE_KEY).isEmpty(),
                            "The controller must write the captive to disk");
                    BlockEntity restored = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, registries);
                    helper.assertTrue(restored instanceof BeltBlockEntity, "The controller must reload as a Create belt");
                    restored.setLevel(level);
                    CompoundTag roundTrip = restored.saveWithoutMetadata(registries);
                    helper.assertTrue(roundTrip.getLong(DEADLINE_KEY) == saved.getLong(DEADLINE_KEY)
                                    && roundTrip.getLong(PULLEY_KEY) == pulley.asLong()
                                    && roundTrip.getCompound(CAPTIVE_KEY).equals(saved.getCompound(CAPTIVE_KEY)),
                            "Reloading must preserve the deadline, pulley, and captive data");
                    CompoundTag packet = belt.getUpdateTag(registries);
                    helper.assertTrue(packet.contains(PULLEY_KEY) && packet.getLong(PULLEY_KEY) == pulley.asLong(),
                            "The client must know which pulley accepts the wrench");
                    helper.assertFalse(packet.contains(CAPTIVE_KEY), "The captive's entity data must stay off the client packet");

                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
                    helper.assertFalse(rightClick(helper, player, repairShaft).isCanceled(), "A stick must not repair the belt");
                    player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
                    player.setShiftKeyDown(true);
                    helper.assertFalse(rightClick(helper, player, BELT_END).isCanceled(), "Sneak-wrench must retain normal behavior");
                    player.setShiftKeyDown(false);
                    helper.assertFalse(rightClick(helper, player, BELT_START).isCanceled(), "A different pulley must not be repairable");
                    helper.assertFalse(rightClick(helper, player, BELT_START.south()).isCanceled(), "The other pulley's shaft must not be repairable");
                    helper.assertFalse(rightClick(helper, player, BELT_END.north()).isCanceled(), "A perpendicular shaft must not be repairable");
                    helper.assertFalse(rightClick(helper, player, CONTACT_SEGMENT).isCanceled(), "A middle belt segment must not be repairable");
                    helper.assertTrue(BeltJamBehaviour.isJammed(belt) && onlyCargo(helper, belt).beltPosition == frozenPosition[0],
                            "The belt and cargo must stay stopped until a valid repair");
                    assertHeldLeech(helper, captive);
                    var repair = rightClick(helper, player, repairShaft);
                    helper.assertTrue(repair.isCanceled() && repair.getCancellationResult().consumesAction() && wrench.getCount() == 1,
                            "Ordinary right click with the Create wrench on the connected shaft must repair without consuming the wrench");
                    helper.assertFalse(BeltJamBehaviour.isJammed(belt) || belt.getUpdateTag(registries).contains(PULLEY_KEY)
                                    || belt.saveWithoutMetadata(registries).contains(CAPTIVE_KEY),
                            "Manual repair must clear the jam, captive data, and client marker immediately");
                    assertReleasedLeech(helper, captive);
                })
                .thenWaitUntil(() -> {
                    var cargo = onlyCargo(helper, belt);
                    helper.assertTrue(cargo.stack.getCount() == CARGO_COUNT && cargo.beltPosition != frozenPosition[0],
                            "The same cargo must move again after manual repair");
                })
                .thenExecute(() -> {
                    assertReleasedLeech(helper, captive).discard();
                    captureFixture(helper, nextCaptive);
                    helper.assertTrue(rightClick(helper, player, BELT_END).isCanceled() && !BeltJamBehaviour.isJammed(belt),
                            "The wrench must also work directly on the jammed pulley");
                    assertReleasedLeech(helper, nextCaptive);
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void breakingBeltReleasesItsCaptive(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        SlagLeechEntity captive = newCaptive(helper);
        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> {
                    captureFixture(helper, captive);
                    helper.setBlock(CONTACT_SEGMENT, Blocks.AIR);
                })
                .thenWaitUntil(() -> assertReleasedLeech(helper, captive))
                .thenExecuteAfter(20, () -> assertReleasedLeech(helper, captive))
                .thenSucceed();
    }

    private static BeltCaptureLeech newNavigatingLeech(GameTestHelper helper) {
        BeltCaptureLeech leech = new BeltCaptureLeech(helper, false);
        // Movement observed in these tests must be purposeful, not a random stroll.
        leech.removeAllGoals(goal -> goal instanceof WaterAvoidingRandomStrollGoal);
        return leech;
    }

    private static void awaitLoot(GameTestHelper helper, BeltBlockEntity belt, BeltCaptureLeech leech, Item item) {
        if (leech.getDisplayedLoot(0).is(item)) return;
        helper.fail("Waiting for theft of " + item + " from the moving belt at tick " + helper.getTick()
                + "; leech=" + helper.relativeVec(leech.position()) + ", grounded=" + leech.onGround()
                + ", loot=" + leech.getDisplayedLoot(0) + ", cargo=" + belt.getInventory().getTransportedItems().stream()
                        .map(cargo -> cargo.stack + "@" + cargo.beltPosition).toList());
    }

    private static void assertNormalBeltTheft(GameTestHelper helper, BeltBlockEntity belt, BeltCaptureLeech leech) {
        helper.assertTrue(leech.stoleFromBeltTop, "The leech must stand on the belt when it steals, not beside it");
        helper.assertTrue(Math.abs(belt.getSpeed()) == NORMAL_BELT_RPM && !BeltJamBehaviour.isJammed(belt),
                "The belt must remain powered at 32 RPM and unjammed after theft");
    }

    private static SlagLeechEntity newCaptive(GameTestHelper helper) {
        var leech = new BeltCaptureLeech(helper, true);
        var loot = NonNullList.withSize(SlagLeechEntity.MAX_STOLEN_ITEMS, ItemStack.EMPTY);
        loot.set(0, new ItemStack(Items.COPPER_INGOT, 2));
        loot.set(1, new ItemStack(Items.IRON_INGOT, 3));
        CompoundTag saved = leech.saveWithoutId(new CompoundTag());
        saved.put("StolenItems", ContainerHelper.saveAllItems(new CompoundTag(), loot, helper.getLevel().registryAccess()));
        leech.load(saved);
        leech.setNoAi(true);
        leech.setCustomName(CAPTIVE_NAME);
        leech.setHealth(CAPTIVE_HEALTH);
        return leech;
    }

    private static void spawnOnBelt(GameTestHelper helper, SlagLeechEntity leech) {
        spawnOnBelt(helper, leech, CONTACT_SEGMENT);
    }

    private static void spawnOnBelt(GameTestHelper helper, SlagLeechEntity leech, BlockPos segment) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(segment);
        leech.setPos(Vec3.atBottomCenterOf(pos.above()));
        leech.setPersistenceRequired();
        helper.assertTrue(level.noCollision(leech), "The leech must start in clear space above the belt");
        helper.assertTrue(level.addFreshEntity(leech), "Failed to spawn the leech above the belt");
        leech.move(MoverType.SELF, new Vec3(0, -0.5D, 0));
    }

    private static void captureFixture(GameTestHelper helper, SlagLeechEntity captive) {
        spawnOnBelt(helper, captive);
        helper.assertTrue(BeltJamBehaviour.tryCapture(helper.getBlockEntity(CONTACT_SEGMENT), captive),
                "Failed to capture the leech for the jam fixture");
        assertHeldLeech(helper, captive);
    }

    private static void assertHeldLeech(GameTestHelper helper, SlagLeechEntity captive) {
        helper.assertTrue(helper.getLevel().getEntity(captive.getUUID()) == null,
                "The captive UUID must not be indexed as a live entity");
        helper.assertEntityNotPresent(ModEntityTypes.SLAG_LEECH.get());
        helper.assertTrue(helper.getEntities(EntityType.ITEM).isEmpty(), "Capture must not drop the leech's loot");
    }

    private static SlagLeechEntity assertReleasedLeech(GameTestHelper helper, SlagLeechEntity original) {
        var entities = helper.getEntities(ModEntityTypes.SLAG_LEECH.get());
        helper.assertTrue(entities.size() == 1, "Exactly one leech must be released, found " + entities.size());
        var released = entities.getFirst();
        helper.assertTrue(released.getUUID().equals(original.getUUID()) && released.getHealth() == CAPTIVE_HEALTH
                        && CAPTIVE_NAME.equals(released.getCustomName()),
                "Release must preserve the captive's UUID, health, and custom name");
        var originalLoot = original.saveWithoutId(new CompoundTag()).getCompound("StolenItems");
        var releasedLoot = released.saveWithoutId(new CompoundTag()).getCompound("StolenItems");
        helper.assertTrue(released.getStolenItemCount() == 5 && releasedLoot.equals(originalLoot),
                "Release must preserve the captive's stolen items, including their types and counts");
        return released;
    }

    private static GameTestSequence startChase(GameTestHelper helper, BeltBlockEntity belt, BeltCaptureLeech leech) {
        return helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> {
                    // Start beyond theft reach but close enough for the AI to find cargo moving away from the leech.
                    float offset = CHASE_SEGMENT.getX() - BELT_START.getX() + 0.5F;
                    stockBelt(belt, offset + belt.getMovementFacing().getStepX() * 1.35F);
                    spawnOnBelt(helper, leech, CHASE_SEGMENT);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(leech.getStolenItemCount() == 0 && !BeltJamBehaviour.isJammed(belt),
                            "The leech must ride the belt before theft or capture");
                    Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(CHASE_SEGMENT));
                    Vec3 direction = Vec3.atLowerCornerOf(belt.getMovementFacing().getNormal());
                    helper.assertTrue(leech.captureRolls > 0 && leech.position().subtract(start).dot(direction) > 1e-4,
                            "Waiting for the belt to move the pursuing leech; rolls=" + leech.captureRolls
                                    + ", leech=" + helper.relativeVec(leech.position()));
                    assertBeltContact(helper, belt, leech);
                });
    }

    private static void assertBeltContact(GameTestHelper helper, BeltBlockEntity belt, SlagLeechEntity leech) {
        helper.assertTrue(leech.onGround() && belt.passengers != null && belt.passengers.containsKey(leech),
                "The leech must be grounded and registered in Create's belt contact map");
    }

    private static void assertNotCarried(GameTestHelper helper, BeltBlockEntity belt, BeltCaptureLeech leech,
                                         Vec3 position, int previousRolls) {
        helper.assertTrue(leech.isAlive() && leech.position().subtract(position).horizontalDistanceSqr() < 1e-10,
                "The belt must not carry the leech without eligible cargo");
        helper.assertTrue(leech.captureRolls == previousRolls, "No capture roll is allowed without eligible cargo");
        helper.assertTrue(Math.abs(belt.getSpeed()) == BELT_RPM && !BeltJamBehaviour.isJammed(belt),
                "The belt must stay powered and unjammed");
    }

    private static final class BeltCaptureLeech extends SlagLeechEntity {
        private boolean capture;
        private int captureRolls;
        private boolean stoleFromBeltTop;

        BeltCaptureLeech(GameTestHelper helper, boolean capture) {
            super(ModEntityTypes.SLAG_LEECH.get(), helper.getLevel());
            this.capture = capture;
        }

        void preventWalking() {
            // Leave goal selection and ticks enabled, but distinguish conveyor displacement from AI walking.
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        }

        @Override
        public void aiStep() {
            int before = getStolenItemCount();
            // Goal selection and theft run before travel changes the leech's support for this tick.
            boolean supportedByBelt = onGround() && level().getBlockEntity(getOnPos()) instanceof BeltBlockEntity;
            super.aiStep();
            if (getStolenItemCount() > before) stoleFromBeltTop = supportedByBelt;
        }

        @Override
        protected boolean rollBeltCapture() {
            captureRolls++;
            return capture;
        }
    }

    private static PlayerInteractEvent.RightClickBlock rightClick(GameTestHelper helper, Player player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit));
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void leechBesideBeltCannotStealWhenTopIsInaccessible(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        BeltCaptureLeech leech = new BeltCaptureLeech(helper, true);
        BlockPos beside = CHASE_SEGMENT.south();
        // The lowered aisle makes the belt too high to climb without blocking the view of the moving brass.
        for (BlockPos floor : BlockPos.betweenClosed(BELT_START.north().west().below(), BELT_END.south().east().below())) {
            if (floor.getZ() != BELT_START.getZ() || floor.getX() < BELT_START.getX() || floor.getX() > BELT_END.getX()) {
                helper.setBlock(floor, Blocks.STONE_SLAB);
            }
        }
        // Don't let the leech use the motor as a step up to the controller pulley.
        helper.setBlock(BELT_START.north().above(), Blocks.STONE);

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> stockBelt(belt))
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt))
                .thenExecute(() -> {
                    var level = helper.getLevel();
                    leech.setPos(Vec3.atBottomCenterOf(helper.absolutePos(beside)));
                    leech.setPersistenceRequired();
                    helper.assertTrue(level.noCollision(leech) && level.addFreshEntity(leech), "Failed to spawn beside the belt");
                })
                .thenExecuteFor(60, () -> {
                    helper.assertTrue(leech.isAlive() && leech.getStolenItemCount() == 0,
                            "A leech must not take cargo from beside the belt");
                    helper.assertTrue(onlyCargo(helper, belt).stack.getCount() == CARGO_COUNT,
                            "The belt must retain all of its moving brass");
                    helper.assertTrue(leech.captureRolls == 0 && !BeltJamBehaviour.isJammed(belt),
                            "Being beside the belt must not trigger capture");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 160)
    public static void physicallyInaccessibleBeltFallsBackToChest(GameTestHelper helper) {
        BeltBlockEntity belt = placePoweredBelt(helper);
        encloseBelt(helper);
        ChestBlockEntity chest = placeStockedChest(helper);
        SlagLeechEntity leech = new SlagLeechEntity(ModEntityTypes.SLAG_LEECH.get(), helper.getLevel());

        helper.startSequence()
                .thenWaitUntil(() -> awaitPoweredBelt(helper, belt))
                .thenExecute(() -> stockBelt(belt))
                .thenWaitUntil(() -> awaitMovingCargo(helper, belt))
                .thenExecute(() -> {
                    for (int i = 0; i < belt.beltLength; i++) {
                        BeltBlockEntity segment = helper.getBlockEntity(BELT_START.east(i));
                        helper.assertFalse(segment.covered, "Use open belt segments inside a sealed room, not covered belt segments");
                    }
                    spawnLeech(helper, leech, CHEST.west(3));
                })
                .thenWaitUntil(() -> awaitTheft(helper, belt, chest, leech, "the reachable chest"))
                .thenExecute(() -> {
                    helper.assertTrue(chest.getItem(0).isEmpty() && leech.getStolenItemCount() == 1,
                            "The leech must take the chest's only ingot when it cannot reach the belt");
                    helper.assertTrue(onlyCargo(helper, belt).stack.getCount() == CARGO_COUNT,
                            "The moving cargo on the inaccessible belt must remain untouched");
                    helper.assertFalse(BeltJamBehaviour.isJammed(belt), "Chest theft must not jam the belt");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR)
    public static void displayedLootRestoresDistinctSingleItemsFromStolenItems(GameTestHelper helper) {
        SlagLeechEntity leech = new SlagLeechEntity(ModEntityTypes.SLAG_LEECH.get(), helper.getLevel());
        helper.assertTrue(leech.getDisplayedLoot(0).isEmpty() && leech.getDisplayedLoot(1).isEmpty(),
                "A new leech must not display any items");

        var loot = NonNullList.withSize(SlagLeechEntity.MAX_STOLEN_ITEMS, ItemStack.EMPTY);
        loot.set(0, new ItemStack(Items.COPPER_INGOT, 2));
        loot.set(1, new ItemStack(Items.COPPER_INGOT, 3));
        loot.set(2, new ItemStack(Items.IRON_INGOT, 2));
        loot.set(3, new ItemStack(Items.IRON_INGOT, 3));
        CompoundTag saved = leech.saveWithoutId(new CompoundTag());
        saved.put("StolenItems", ContainerHelper.saveAllItems(new CompoundTag(), loot, helper.getLevel().registryAccess()));
        leech.load(saved);

        ItemStack first = leech.getDisplayedLoot(0);
        ItemStack second = leech.getDisplayedLoot(1);
        helper.assertTrue(first.getCount() == 1 && second.getCount() == 1, "Display stacks must each contain exactly one item");
        helper.assertTrue((first.is(Items.COPPER_INGOT) && second.is(Items.IRON_INGOT))
                        || (first.is(Items.IRON_INGOT) && second.is(Items.COPPER_INGOT)),
                "The displayed items must be the two distinct item types from StolenItems");
        helper.assertTrue(leech.getStolenItemCount() == 10, "Building the display must not change the saved loot counts");
        helper.succeed();
    }

    private static BeltBlockEntity placePoweredBelt(GameTestHelper helper) {
        return placePoweredBelt(helper, BELT_RPM);
    }

    private static BeltBlockEntity placePoweredBelt(GameTestHelper helper, int rpm) {
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        helper.setBlock(BELT_START, shaft);
        helper.setBlock(BELT_END, shaft);
        BeltConnectorItem.createBelts(helper.getLevel(), helper.absolutePos(BELT_START), helper.absolutePos(BELT_END));

        BlockPos motorPos = BELT_START.north();
        helper.setBlock(motorPos, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(CreativeMotorBlock.FACING, Direction.SOUTH));
        CreativeMotorBlockEntity motor = helper.getBlockEntity(motorPos);
        motor.generatedSpeed.setValue(rpm);
        return helper.getBlockEntity(BELT_START);
    }

    private static void awaitPoweredBelt(GameTestHelper helper, BeltBlockEntity belt) {
        awaitPoweredBelt(helper, belt, BELT_RPM);
    }

    private static void awaitPoweredBelt(GameTestHelper helper, BeltBlockEntity belt, int rpm) {
        helper.assertTrue(belt != null && belt.isController() && belt.beltLength == 5 && Math.abs(belt.getSpeed()) == rpm,
                "Waiting for the creative motor to power the five-segment belt at " + rpm + " RPM");
    }

    private static float upstreamOffset(BeltBlockEntity belt) {
        return belt.getDirectionAwareBeltMovementSpeed() > 0 ? 0.5F : belt.beltLength - 0.5F;
    }

    private static void stockBelt(BeltBlockEntity belt) {
        stockBelt(belt, CARGO_START);
    }

    private static void stockBelt(BeltBlockEntity belt, float position) {
        stockBelt(belt, position, AllItems.BRASS_INGOT.get());
    }

    private static void stockBelt(BeltBlockEntity belt, float position, Item item) {
        var cargo = new TransportedItemStack(new ItemStack(item, CARGO_COUNT));
        cargo.beltPosition = cargo.prevBeltPosition = position;
        cargo.insertedAt = (int) position;
        belt.getInventory().addItem(cargo);
    }

    private static void awaitMovingCargo(GameTestHelper helper, BeltBlockEntity belt) {
        var cargo = onlyCargo(helper, belt);
        helper.assertTrue(cargo.stack.getCount() == CARGO_COUNT && cargo.beltPosition != CARGO_START
                        && !BeltJamBehaviour.isJammed(belt),
                "Waiting for the full stack of brass to move on an unjammed belt");
    }

    private static void awaitMovingCargo(GameTestHelper helper, BeltBlockEntity belt, Item item) {
        var cargo = belt.getInventory().getTransportedItems();
        helper.assertTrue(cargo.size() == 1 && cargo.getFirst().stack.is(item)
                        && cargo.getFirst().stack.getCount() == CARGO_COUNT
                        && cargo.getFirst().beltPosition != cargo.getFirst().prevBeltPosition
                        && !BeltJamBehaviour.isJammed(belt),
                "Waiting for one full moving stack of " + item + " on the unjammed belt");
    }

    private static TransportedItemStack onlyCargo(GameTestHelper helper, BeltBlockEntity belt) {
        var cargo = belt.getInventory().getTransportedItems();
        helper.assertTrue(cargo.size() == 1 && cargo.getFirst().stack.is(AllItems.BRASS_INGOT.get()),
                "Expected one brass stack on the belt, found " + cargo.size() + " stacks");
        return cargo.getFirst();
    }

    private static TransportedItemStack assertConservedRemainder(GameTestHelper helper, BeltBlockEntity belt, SlagLeechEntity leech) {
        var cargo = onlyCargo(helper, belt);
        helper.assertTrue(cargo.stack.getCount() + leech.getStolenItemCount() == CARGO_COUNT,
                "The amount remaining plus the amount stolen must equal the original cargo count");
        helper.assertTrue(helper.getEntities(EntityType.ITEM).isEmpty(), "The conveyor must not drop cargo during the jam");
        return cargo;
    }

    private static ChestBlockEntity placeStockedChest(GameTestHelper helper) {
        helper.setBlock(CHEST, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(CHEST);
        chest.setItem(0, new ItemStack(Items.IRON_INGOT));
        return chest;
    }

    private static void spawnLeech(GameTestHelper helper, SlagLeechEntity leech, BlockPos pos) {
        var level = helper.getLevel();
        BlockPos spawn = helper.absolutePos(pos);
        leech.setPos(Vec3.atBottomCenterOf(spawn));
        leech.setPersistenceRequired();
        helper.assertTrue(level.getBlockState(spawn.below()).is(Blocks.STONE) && level.noCollision(leech),
                "Leech spawn must be clear and directly above the stone floor: " + pos);
        helper.assertTrue(level.addFreshEntity(leech), "Failed to spawn the navigating leech at " + pos);
    }

    private static void awaitTheft(GameTestHelper helper, BeltBlockEntity belt, ChestBlockEntity chest,
                                   SlagLeechEntity leech, String target) {
        if (leech.getStolenItemCount() > 0) return;
        var nav = leech.getNavigation();
        var path = nav.getPath();
        var end = path == null ? null : path.getEndNode();
        var cargo = belt.getInventory().getTransportedItems();
        helper.fail("Waiting for theft from " + target + " at tick " + helper.getTick()
                + "; leech=" + helper.relativeVec(leech.position()) + ", grounded=" + leech.onGround()
                + ", alive=" + leech.isAlive() + ", removed=" + leech.getRemovalReason() + ", noAI=" + leech.isNoAi()
                + ", navigation target=" + (nav.getTargetPos() == null ? null : helper.relativePos(nav.getTargetPos()))
                + ", path end=" + (end == null ? null : helper.relativePos(end.asBlockPos()))
                + ", done=" + nav.isDone() + ", stuck=" + nav.isStuck()
                + ", chest=" + chest.getItem(0) + " at " + helper.relativePos(chest.getBlockPos())
                + ", belt RPM=" + belt.getSpeed() + ", jammed=" + BeltJamBehaviour.isJammed(belt)
                + ", cargo=" + cargo.stream().map(stack -> stack.stack + "@" + stack.beltPosition).toList()
                + ", mobGriefing=" + helper.getLevel().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING));
    }

    private static void encloseBelt(GameTestHelper helper) {
        // The walls and roof prevent any path to the belt but leave air directly above the cargo.
        int roofY = WALK_Y + 2;
        for (BlockPos pos : BlockPos.betweenClosed(0, WALK_Y, 0, 6, roofY, 3)) {
            if (pos.getX() == 0 || pos.getX() == 6 || pos.getZ() == 0 || pos.getZ() == 3 || pos.getY() == roofY) {
                helper.setBlock(pos, Blocks.STONE);
            }
        }
    }
}

package org.kurw1k.create_slag_leech.entity;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlock;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.press.PressingBehaviour;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.base.BasinTrapBehaviour;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;
import org.kurw1k.create_slag_leech.index.ModItems;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;

@GameTestHolder(CreateSlagLeech.MOD_ID)
@PrefixGameTestTemplate(false)
public class CompressionCupGameTests {
    private static final String FLOOR = "compression_cup_floor";
    private static final BlockPos BASIN = new BlockPos(3, 2, 3);
    private static final BlockPos PRESS = BASIN.above(2);
    private static final String TRAP_TAG = "SlagLeechTrap";
    private static final String CAPTIVE_NAME = "GameTest captive";

    @GameTest(template = FLOOR, timeoutTicks = 600)
    public static void thrownBrassAndPoweredPress(GameTestHelper helper) {
        BasinBlockEntity basin = placeBasin(helper);
        MechanicalPressBlockEntity press = placePoweredPress(helper);
        PressingBehaviour motion = press.getPressingBehaviour();

        ItemEntity[] thrownBait = new ItemEntity[1];
        SlagLeechEntity[] entrant = new SlagLeechEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> trap(helper))
                .thenExecute(() -> toss(helper, new ItemStack(Items.SNOW_BLOCK, 9)))
                .thenWaitUntil(() -> awaitIce(helper, basin, press, "before capture"))
                .thenExecute(() -> {
                    takeIce(helper, basin);
                    thrownBait[0] = tossBrassAtAngle(helper, 1);
                })
                .thenWaitUntil(() -> awaitBait(helper))
                .thenExecute(() -> {
                    helper.assertTrue(thrownBait[0].isRemoved() && countBrass(basin) == 1,
                            "The bait must stay in Create's own inventory, where its renderer can see it");
                    entrant[0] = spawnLeech(helper, new BlockPos(1, 2, 1));
                    entrant[0].setNoAi(false);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(trap(helper).isOccupied(), "Waiting for the leech to climb into the basin under the press");
                    helper.assertTrue(entrant[0].isRemoved() && BasinTrapBehaviour.isInside(entrant[0], helper.absolutePos(BASIN)),
                            "The leech must move all the way into the ordinary basin before capture");
                })
                .thenWaitUntil(() -> helper.assertTrue(motion.running && motion.onBasin()
                                && motion.runningTicks > PressingBehaviour.CYCLE / 2,
                        "Waiting for the trap stroke to pass its midpoint"))
                .thenExecute(() -> {
                    helper.assertTrue(trap(helper).isOccupied(), "The leech must remain until the full stroke finishes");
                    helper.assertTrue(countBrass(basin) == 0 && helper.getEntities(EntityType.ITEM).isEmpty(),
                            "Capture must take the only ingot without dropping anything before the end of the stroke");
                    assertClientCapture(helper, basin, true);
                })
                .thenWaitUntil(() -> helper.assertFalse(trap(helper).isOccupied(), "Waiting for the full stroke"))
                .thenExecuteAfter(20, () -> {
                    assertPayout(helper, basin);
                    toss(helper, new ItemStack(Items.SNOW_BLOCK, 9));
                })
                .thenWaitUntil(() -> awaitIce(helper, basin, press, "after capture"))
                .thenExecute(() -> {
                    takeIce(helper, basin);
                    assertPayout(helper, basin);
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 240)
    public static void secondBrassIngotDisarmsBaitAndBothCanBePressed(GameTestHelper helper) {
        BasinBlockEntity basin = placeBasin(helper);
        MechanicalPressBlockEntity press = placePoweredPress(helper);
        tossBrass(helper, 1);

        helper.startSequence()
                .thenWaitUntil(() -> awaitBait(helper))
                .thenExecute(() -> {
                    helper.assertTrue(countBrass(basin) == 1, "A single ingot must stay in the input inventory");
                    tossBrass(helper, 1);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(countBrass(basin) == 2, "Waiting for the second ingot to join the first");
                    helper.assertFalse(trap(helper).canLure(), "Two ingots must not lure a leech");
                })
                .thenExecute(() -> tossBrass(helper, 7))
                .thenWaitUntil(() -> awaitBrassBlock(helper, basin, press))
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 240)
    public static void thrownBrassStackUsesTheNormalPressRecipe(GameTestHelper helper) {
        BasinBlockEntity basin = placeBasin(helper);
        MechanicalPressBlockEntity press = placePoweredPress(helper);
        ItemEntity thrown = tossBrassAtAngle(helper, 9);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(thrown.isRemoved() && countBrass(basin) == 9, "All nine ingots must enter Create's input inventory");
                    helper.assertFalse(trap(helper).canLure(), "A thrown stack must never be split into bait");
                })
                .thenWaitUntil(() -> awaitBrassBlock(helper, basin, press))
                .thenSucceed();
    }

    @GameTest(template = FLOOR)
    public static void legacySavedBaitMovesIntoTheBasinInventory(GameTestHelper helper) {
        BasinBlockEntity basin = placeBasin(helper);
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var oldBait = new CompoundTag();
        oldBait.put("Bait", new ItemStack(AllItems.BRASS_INGOT.get()).save(registries));
        var saved = basin.saveWithFullMetadata(registries);
        saved.put(TRAP_TAG, oldBait);
        BlockPos pos = helper.absolutePos(BASIN);
        var restored = (BasinBlockEntity) BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, registries);
        level.setBlockEntity(restored);

        helper.startSequence()
                .thenWaitUntil(() -> awaitBait(helper))
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(countBrass(restored) == 1 && helper.getEntities(EntityType.ITEM).isEmpty(),
                            "The old bait must become exactly one ingot in the normal inventory");
                    helper.assertFalse(restored.saveWithoutMetadata(registries).contains(TRAP_TAG),
                            "The restored ingot must not also remain in the old bait slot");
                })
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = BasinTrapBehaviour.CAPTURE_TICKS + 100)
    public static void savedCaptiveExpiresWithoutPress(GameTestHelper helper) {
        BasinBlockEntity basin = placeBasin(helper);
        tossBrass(helper, 1);
        SlagLeechEntity original = spawnLeech(helper, BASIN.east());
        var level = helper.getLevel();
        var registries = level.registryAccess();

        helper.startSequence()
                .thenWaitUntil(() -> awaitBait(helper))
                .thenExecute(() -> {
                    helper.assertFalse(trap(helper).capture(original), "A leech beside the basin must not be captured");
                    original.setPos(Vec3.atBottomCenterOf(helper.absolutePos(BASIN)).add(0, 0.125D, 0));
                    capture(helper, original);
                    CompoundTag savedTrap = basin.saveWithFullMetadata(registries).getCompound(TRAP_TAG);
                    helper.assertTrue(savedTrap.getLong("Deadline") == level.getGameTime() + BasinTrapBehaviour.CAPTURE_TICKS,
                            "Capture must persist its absolute five-minute deadline");
                })
                .thenExecuteAfter(20, () -> {
                    CompoundTag saved = basin.saveWithFullMetadata(registries);
                    CompoundTag savedTrap = saved.getCompound(TRAP_TAG);
                    BlockPos pos = helper.absolutePos(BASIN);
                    BlockEntity restored = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, registries);
                    helper.assertTrue(restored instanceof BasinBlockEntity && restored.getType() == AllBlockEntityTypes.BASIN.get(),
                            "The saved NBT must reload as an ordinary Create basin");
                    level.setBlockEntity(restored);
                    helper.assertTrue(trap(helper).isOccupied(), "Reload must restore the live trap's occupied state");
                    CompoundTag roundTrip = restored.saveWithoutMetadata(registries).getCompound(TRAP_TAG);
                    helper.assertTrue(roundTrip.getLong("Deadline") == savedTrap.getLong("Deadline"), "Reload must not reset the deadline");
                    ItemStack bait = ItemStack.parseOptional(registries, roundTrip.getCompound("Bait"));
                    helper.assertTrue(bait.is(AllItems.BRASS_INGOT.get()) && bait.getCount() == 1, "Reload must preserve one brass bait ingot");
                    helper.assertTrue(savedTrap.contains("Captive", Tag.TAG_COMPOUND)
                                    && savedTrap.getCompound("Captive").equals(roundTrip.getCompound("Captive")),
                            "Reload must preserve the captive's NBT");
                })
                .thenExecuteAfter(BasinTrapBehaviour.CAPTURE_TICKS - 21, () -> {
                    helper.assertTrue(trap(helper).isOccupied(), "The restored trap must hold the captive until the deadline");
                    helper.assertTrue(helper.getEntities(ModEntityTypes.SLAG_LEECH.get()).isEmpty(), "No leech may escape before the deadline");
                    helper.assertTrue(helper.getEntities(EntityType.ITEM).isEmpty(), "Waiting for expiry must not drop anything");
                })
                .thenExecuteAfter(2, () -> assertReleased(helper, original))
                .thenExecuteAfter(20, () -> assertReleased(helper, original))
                .thenSucceed();
    }

    @GameTest(template = FLOOR)
    public static void basinChanceOnlyRollsWhenBothTargetsExist(GameTestHelper helper) {
        IntSupplier unexpectedRoll = () -> { throw new GameTestAssertException("Do not roll without both targets"); };
        helper.assertFalse(SlagLeechEntity.chooseCup(false, false, unexpectedRoll), "No target is available");
        helper.assertFalse(SlagLeechEntity.chooseCup(false, true, unexpectedRoll), "Choose the only available chest");
        helper.assertTrue(SlagLeechEntity.chooseCup(true, false, unexpectedRoll), "Choose the only available basin");
        for (int roll = 0; roll < 10; roll++) {
            int value = roll;
            AtomicInteger calls = new AtomicInteger();
            boolean choseBasin = SlagLeechEntity.chooseCup(true, true, () -> {
                calls.incrementAndGet();
                return value;
            });
            helper.assertTrue(calls.get() == 1, "Both targets must cause exactly one roll");
            helper.assertTrue(choseBasin == (value < 3), "Basin must win exactly rolls 0, 1 and 2; rolled " + value);
        }
        helper.succeed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 180)
    public static void leechKeepsChestChoiceOnTheWay(GameTestHelper helper) {
        assertWalkToTarget(helper, 9, false, false);
    }

    @GameTest(template = FLOOR, timeoutTicks = 180)
    public static void leechWalksToChosenBasin(GameTestHelper helper) {
        assertWalkToTarget(helper, 0, true, false);
    }

    @GameTest(template = FLOOR, timeoutTicks = 180)
    public static void inaccessibleBasinDoesNotEnterTheRoll(GameTestHelper helper) {
        assertWalkToTarget(helper, 0, false, true);
    }

    private static void assertWalkToTarget(GameTestHelper helper, int roll, boolean expectBasin, boolean blockBasin) {
        placeBasin(helper);
        tossBrass(helper, 1);
        BlockPos chestPos = new BlockPos(5, 2, 1);
        helper.setBlock(chestPos, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.COPPER_INGOT, 5));
        AtomicInteger rolls = new AtomicInteger();
        var leech = new SlagLeechEntity(ModEntityTypes.SLAG_LEECH.get(), helper.getLevel()) {
            @Override
            int rollCupChoice() {
                rolls.incrementAndGet();
                return roll;
            }
        };
        helper.startSequence()
                .thenWaitUntil(() -> awaitBait(helper))
                .thenExecute(() -> {
                    if (blockBasin) helper.setBlock(BASIN.above(), Blocks.STONE);
                    leech.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1))));
                    leech.setPersistenceRequired();
                    helper.assertTrue(helper.getLevel().addFreshEntity(leech), "Failed to spawn the navigating leech");
                })
                .thenWaitUntil(() -> {
                    if (expectBasin) helper.assertTrue(trap(helper).isOccupied(), "Waiting for the leech to enter the basin");
                    else helper.assertTrue(leech.getStolenItemCount() > 0, "Waiting for the leech to steal from the chest");
                })
                .thenExecute(() -> {
                    helper.assertTrue(rolls.get() == (blockBasin ? 0 : 1), "Unexpected number of decisions: " + rolls.get());
                    if (expectBasin) {
                        helper.assertTrue(leech.isRemoved(), "Entering the basin must capture the leech");
                        helper.assertTrue(chest.getItem(0).getCount() == 5, "The leech must leave the chest alone");
                    } else {
                        helper.assertTrue(trap(helper).canLure(), "The leech must leave the basin alone");
                    }
                })
                .thenSucceed();
    }

    private static BasinBlockEntity placeBasin(GameTestHelper helper) {
        helper.setBlock(BASIN, AllBlocks.BASIN.get());
        BasinBlockEntity basin = helper.getBlockEntity(BASIN);
        helper.assertTrue(basin.getType() == AllBlockEntityTypes.BASIN.get(), "Expected an ordinary Create basin");
        return basin;
    }

    private static BasinTrapBehaviour trap(GameTestHelper helper) {
        BasinTrapBehaviour trap = BasinTrapBehaviour.get(helper.getBlockEntity(BASIN));
        helper.assertTrue(trap != null, "Waiting for the trap behaviour to attach to the ordinary basin");
        return trap;
    }

    private static void awaitBait(GameTestHelper helper) {
        helper.assertTrue(trap(helper).canLure(), "Waiting for thrown brass to bait the basin");
    }

    private static MechanicalPressBlockEntity placePoweredPress(GameTestHelper helper) {
        helper.setBlock(PRESS, AllBlocks.MECHANICAL_PRESS.getDefaultState()
                .setValue(MechanicalPressBlock.HORIZONTAL_FACING, Direction.EAST));
        helper.setBlock(PRESS.west(), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.EAST));
        return helper.getBlockEntity(PRESS);
    }

    private static void awaitIce(GameTestHelper helper, BasinBlockEntity basin, MechanicalPressBlockEntity press, String phase) {
        PressingBehaviour motion = press.getPressingBehaviour();
        ItemStack output = basin.getOutputInventory().getStackInSlot(0);
        helper.assertTrue(press.getSpeed() != 0 && motion.onBasin() && motion.finished && !motion.running
                        && output.is(Items.ICE) && output.getCount() == 1,
                "Waiting for Create's snow-to-ice recipe to finish " + phase + ": speed=" + press.getSpeed()
                        + ", ticks=" + motion.runningTicks + ", mode=" + motion.mode + ", input="
                        + basin.getInputInventory().getStackInSlot(0) + ", output=" + output);
    }

    private static void awaitBrassBlock(GameTestHelper helper, BasinBlockEntity basin, MechanicalPressBlockEntity press) {
        PressingBehaviour motion = press.getPressingBehaviour();
        ItemStack output = basin.getOutputInventory().getStackInSlot(0);
        helper.assertTrue(motion.onBasin() && motion.finished && !motion.running
                        && output.is(AllBlocks.BRASS_BLOCK.asItem()) && output.getCount() == 1,
                "Create's press must turn nine ingots into one brass block");
        helper.assertTrue(countBrass(basin) == 0 && !trap(helper).isOccupied() && !trap(helper).canLure(),
                "The recipe must consume all nine ingots without triggering the trap");
    }

    private static void takeIce(GameTestHelper helper, BasinBlockEntity basin) {
        ItemStack ice = basin.getOutputInventory().extractItem(0, 1, false);
        helper.assertTrue(ice.is(Items.ICE) && basin.isEmpty(), "The recipe must consume all nine snow blocks and produce exactly one ice");
    }

    private static ItemEntity tossBrass(GameTestHelper helper, int count) {
        return toss(helper, new ItemStack(AllItems.BRASS_INGOT.get(), count));
    }

    private static ItemEntity tossBrassAtAngle(GameTestHelper helper, int count) {
        Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(BASIN)).add(-1.35D, 1.5D, -0.13D);
        ItemEntity item = new ItemEntity(helper.getLevel(), pos.x, pos.y, pos.z, new ItemStack(AllItems.BRASS_INGOT.get(), count));
        item.setDeltaMovement(0.22D, -0.025D, 0.015D);
        item.setDefaultPickUpDelay();
        helper.assertTrue(helper.getLevel().addFreshEntity(item), "Failed to throw brass toward the basin");
        return item;
    }

    private static ItemEntity toss(GameTestHelper helper, ItemStack stack) {
        Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(BASIN)).add(0, 1.125, 0);
        ItemEntity item = new ItemEntity(helper.getLevel(), pos.x, pos.y, pos.z, stack);
        item.setDeltaMovement(0, -0.1, 0);
        item.setDefaultPickUpDelay();
        helper.assertTrue(helper.getLevel().addFreshEntity(item), "Failed to spawn the thrown " + stack);
        return item;
    }

    private static SlagLeechEntity spawnLeech(GameTestHelper helper, BlockPos pos) {
        SlagLeechEntity leech = helper.spawn(ModEntityTypes.SLAG_LEECH.get(), pos);
        leech.setNoAi(true);
        leech.setCustomName(Component.literal(CAPTIVE_NAME));
        var loot = NonNullList.withSize(SlagLeechEntity.MAX_STOLEN_ITEMS, ItemStack.EMPTY);
        loot.set(0, new ItemStack(Items.COPPER_INGOT, 2));
        loot.set(1, new ItemStack(Items.IRON_INGOT));
        CompoundTag data = leech.saveWithoutId(new CompoundTag());
        data.put("StolenItems", ContainerHelper.saveAllItems(new CompoundTag(), loot, helper.getLevel().registryAccess()));
        leech.load(data);
        return leech;
    }

    private static void capture(GameTestHelper helper, SlagLeechEntity leech) {
        BasinTrapBehaviour trap = trap(helper);
        helper.assertTrue(trap.capture(leech), "The baited basin must capture the nearby leech");
        helper.assertTrue(leech.isRemoved(), "Capture must remove the live leech from the world");
        helper.assertTrue(trap.isOccupied(), "The basin trap must be occupied after capture");
        helper.assertFalse(trap.canLure(), "An occupied basin cannot lure another leech");
    }

    private static int countBrass(BasinBlockEntity basin) {
        int count = 0;
        var input = basin.getInputInventory();
        for (int slot = 0; slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.is(AllItems.BRASS_INGOT.get())) count += stack.getCount();
        }
        return count;
    }

    private static void assertClientCapture(GameTestHelper helper, BasinBlockEntity basin, boolean expected) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag update = basin.getUpdateTag(registries);
        helper.assertFalse(update.contains(TRAP_TAG), "Captive and bait NBT must not be sent to the client");
        BasinTrapBehaviour visualState = trap(helper);
        visualState.read(update, registries, true);
        helper.assertTrue(visualState.isCaptiveVisible() == expected, "The basin update tag must synchronize the captive visual");
    }

    private static void assertPayout(GameTestHelper helper, BasinBlockEntity basin) {
        BasinTrapBehaviour trap = trap(helper);
        helper.assertFalse(trap.isOccupied() || trap.canLure(), "The returned bait must not refill the trap");
        helper.assertTrue(basin.isEmpty(), "Payout must not feed any items into the basin inventory");
        helper.assertTrue(helper.getEntities(ModEntityTypes.SLAG_LEECH.get()).isEmpty(), "Compression must not release the leech");
        assertClientCapture(helper, basin, false);
        List<ItemEntity> drops = helper.getEntities(EntityType.ITEM);
        helper.assertTrue(drops.size() == 4, "Expected exactly four payout stacks; found " + drops.size());
        assertDrop(helper, drops, AllItems.BRASS_INGOT.get(), 1);
        assertDrop(helper, drops, Items.COPPER_INGOT, 2);
        assertDrop(helper, drops, Items.IRON_INGOT, 1);
        assertDrop(helper, drops, ModItems.SLAG_BLOCK_ITEM.get(), 1);
    }

    private static void assertDrop(GameTestHelper helper, List<ItemEntity> drops, Item item, int count) {
        helper.assertTrue(drops.stream().filter(entity -> entity.getItem().is(item) && entity.getItem().getCount() == count).count() == 1,
                "Expected one payout stack of " + count + " " + item);
    }

    private static void assertReleased(GameTestHelper helper, SlagLeechEntity original) {
        BasinTrapBehaviour trap = trap(helper);
        helper.assertFalse(trap.isOccupied() || trap.canLure(), "Expiry must clear both the captive and the bait");
        List<SlagLeechEntity> released = helper.getEntities(ModEntityTypes.SLAG_LEECH.get());
        helper.assertTrue(released.size() == 1, "Expiry must release exactly one leech; found " + released.size());
        SlagLeechEntity leech = released.getFirst();
        helper.assertTrue(leech.getUUID().equals(original.getUUID()) && leech.getName().getString().equals(CAPTIVE_NAME),
                "The released leech must keep its saved identity");
        var loot = NonNullList.withSize(SlagLeechEntity.MAX_STOLEN_ITEMS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(leech.saveWithoutId(new CompoundTag()).getCompound("StolenItems"), loot, helper.getLevel().registryAccess());
        helper.assertTrue(loot.get(0).is(Items.COPPER_INGOT) && loot.get(0).getCount() == 2
                && loot.get(1).is(Items.IRON_INGOT) && leech.getStolenItemCount() == 3, "The released leech must keep its exact stolen items");
        helper.assertTrue(helper.getEntities(EntityType.ITEM).isEmpty(), "Expiry must not drop loot, bait, or slag");
    }
}

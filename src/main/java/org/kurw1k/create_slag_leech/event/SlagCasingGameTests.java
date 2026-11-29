package org.kurw1k.create_slag_leech.event;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.simpleRelays.encased.EncasedCogwheelBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.index.ModBlocks;
import org.kurw1k.create_slag_leech.index.ModItems;

import java.util.List;

@GameTestHolder(CreateSlagLeech.MOD_ID)
@PrefixGameTestTemplate(false)
public class SlagCasingGameTests {
    private static final String FLOOR = "compression_cup_floor";
    private static final BlockPos SHAFT = new BlockPos(3, 2, 3);

    @GameTest(template = FLOOR)
    public static void slagBlockCraftsRecoverableCasing(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipeId = ResourceLocation.fromNamespaceAndPath(CreateSlagLeech.MOD_ID, "crafting/slag_casing");
        var recipe = (CraftingRecipe) level.getRecipeManager().byKey(recipeId).orElseThrow().value();
        var input = CraftingInput.of(2, 1, List.of(new ItemStack(ModItems.SLAG_BLOCK_ITEM.get()), new ItemStack(Items.STRIPPED_OAK_LOG)));
        helper.assertTrue(recipe.matches(input, level) && recipe.assemble(input, level.registryAccess()).is(ModItems.SLAG_CASING_ITEM.get()),
                "A slag block and stripped log must craft the casing");
        helper.setBlock(SHAFT, ModBlocks.SLAG_CASING.get());
        var drops = Block.getDrops(level.getBlockState(helper.absolutePos(SHAFT)), level, helper.absolutePos(SHAFT),
                null, null, new ItemStack(Items.IRON_PICKAXE));
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(ModItems.SLAG_CASING_ITEM.get()), "The casing must drop itself");
        helper.succeed();
    }

    @GameTest(template = FLOOR)
    public static void encasedShaftLetsLightThroughLikeCreate(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(SHAFT);
        for (Direction.Axis axis : Direction.Axis.values()) {
            var stock = AllBlocks.ANDESITE_ENCASED_SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, axis);
            var slag = ModBlocks.SLAG_ENCASED_SHAFT.get().defaultBlockState().setValue(RotatedPillarKineticBlock.AXIS, axis);
            helper.assertTrue(!slag.canOcclude() && slag.getLightBlock(level, pos) == stock.getLightBlock(level, pos)
                            && slag.getLightEmission() == stock.getLightEmission(),
                    "Slag encasing must block the same amount of light as Create's encasing without emitting any light: " + axis);
        }
        helper.succeed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 160)
    public static void encasedShaftKeepsWaterAndRotation(GameTestHelper helper) {
        helper.setBlock(SHAFT.west(), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.EAST));
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.X);
        helper.setBlock(SHAFT, shaft.setValue(BlockStateProperties.WATERLOGGED, true));
        helper.setBlock(SHAFT.east(), shaft);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pos = helper.absolutePos(SHAFT);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var casing = new ItemStack(ModItems.SLAG_CASING_ITEM.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, casing);

        helper.startSequence()
                .thenWaitUntil(() -> expectRotation(helper))
                .thenExecute(() -> {
                    var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
                    NeoForge.EVENT_BUS.post(event);
                    helper.assertTrue(event.isCanceled() && casing.getCount() == 1, "Applying the casing must consume exactly one item");
                    helper.assertBlockPresent(ModBlocks.SLAG_ENCASED_SHAFT.get(), SHAFT);
                    helper.assertBlockProperty(SHAFT, RotatedPillarKineticBlock.AXIS, Direction.Axis.X);
                    helper.assertBlockProperty(SHAFT, BlockStateProperties.WATERLOGGED, true);
                })
                .thenExecuteAfter(5, () -> expectRotation(helper))
                .thenExecute(() -> {
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AllItems.WRENCH.get()));
                    player.setShiftKeyDown(true);
                    var state = helper.getLevel().getBlockState(pos);
                    var result = ModBlocks.SLAG_ENCASED_SHAFT.get().onSneakWrenched(state,
                            new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                    helper.assertTrue(result.consumesAction(), "Sneak-wrench must remove the casing");
                    helper.assertBlockPresent(AllBlocks.SHAFT.get(), SHAFT);
                    helper.assertBlockProperty(SHAFT, RotatedPillarKineticBlock.AXIS, Direction.Axis.X);
                    helper.assertBlockProperty(SHAFT, BlockStateProperties.WATERLOGGED, true);
                })
                .thenExecuteAfter(5, () -> expectRotation(helper))
                .thenSucceed();
    }

    @GameTest(template = FLOOR, timeoutTicks = 160)
    public static void encasedSmallCogwheelKeepsGearMesh(GameTestHelper helper) {
        testCogwheelEncasing(helper, false);
    }

    @GameTest(template = FLOOR, timeoutTicks = 160)
    public static void encasedLargeCogwheelKeepsGearMesh(GameTestHelper helper) {
        testCogwheelEncasing(helper, true);
    }

    private static void testCogwheelEncasing(GameTestHelper helper, boolean large) {
        Block bare = (large ? AllBlocks.LARGE_COGWHEEL : AllBlocks.COGWHEEL).get();
        var encased = (large ? ModBlocks.SLAG_ENCASED_LARGE_COGWHEEL : ModBlocks.SLAG_ENCASED_COGWHEEL).get();
        BlockPos gearNeighbor = large ? SHAFT.north().above() : SHAFT.north();
        helper.setBlock(SHAFT.west(), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.EAST));
        var plainCog = bare.defaultBlockState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.X)
                .setValue(BlockStateProperties.WATERLOGGED, true);
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.X);
        helper.setBlock(SHAFT, plainCog);
        helper.setBlock(SHAFT.east(), shaft);
        helper.setBlock(gearNeighbor, AllBlocks.COGWHEEL.getDefaultState()
                .setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.X));
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pos = helper.absolutePos(SHAFT);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var casing = new ItemStack(ModItems.SLAG_CASING_ITEM.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, casing);

        helper.startSequence()
                .thenWaitUntil(() -> expectCogwheelRotation(helper, gearNeighbor, large))
                .thenExecute(() -> {
                    var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
                    NeoForge.EVENT_BUS.post(event);
                    helper.assertTrue(event.isCanceled() && event.getCancellationResult().consumesAction() && casing.getCount() == 1,
                            "Encasing a cogwheel must consume exactly one casing");
                    helper.assertBlockPresent(encased, SHAFT);
                    helper.assertBlockProperty(SHAFT, RotatedPillarKineticBlock.AXIS, Direction.Axis.X);
                    helper.assertBlockProperty(SHAFT, BlockStateProperties.WATERLOGGED, true);
                    helper.assertBlockProperty(SHAFT, EncasedCogwheelBlock.TOP_SHAFT, true);
                    helper.assertBlockProperty(SHAFT, EncasedCogwheelBlock.BOTTOM_SHAFT, true);
                })
                .thenExecuteAfter(5, () -> expectCogwheelRotation(helper, gearNeighbor, large))
                .thenExecute(() -> {
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AllItems.WRENCH.get()));
                    player.setShiftKeyDown(true);
                    var state = helper.getLevel().getBlockState(pos);
                    var result = encased.onSneakWrenched(state, new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                    helper.assertTrue(result.consumesAction(), "The wrench must remove the cogwheel casing");
                    helper.assertBlockState(SHAFT, plainCog::equals, () -> "Removing the casing must restore the original cogwheel");
                })
                .thenExecuteAfter(5, () -> expectCogwheelRotation(helper, gearNeighbor, large))
                .thenSucceed();
    }

    private static void expectCogwheelRotation(GameTestHelper helper, BlockPos gearNeighbor, boolean large) {
        expectRotation(helper);
        KineticBlockEntity driven = helper.getBlockEntity(SHAFT);
        KineticBlockEntity meshed = helper.getBlockEntity(gearNeighbor);
        helper.assertTrue(meshed.getSpeed() == driven.getSpeed() * (large ? -2 : -1), "The meshed cogwheel must keep its speed ratio");
    }

    private static void expectRotation(GameTestHelper helper) {
        KineticBlockEntity shaft = helper.getBlockEntity(SHAFT);
        KineticBlockEntity downstream = helper.getBlockEntity(SHAFT.east());
        helper.assertTrue(shaft.getSpeed() != 0 && downstream.getSpeed() == shaft.getSpeed(), "The downstream shaft must rotate");
    }
}

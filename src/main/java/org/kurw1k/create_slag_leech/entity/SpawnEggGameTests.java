package org.kurw1k.create_slag_leech.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;
import org.kurw1k.create_slag_leech.index.ModItems;

@GameTestHolder(CreateSlagLeech.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpawnEggGameTests {
    private static final String FLOOR = "compression_cup_floor";

    @GameTest(template = FLOOR)
    public static void spawnEggSpawnsOneSlagLeech(GameTestHelper helper) {
        BlockPos floor = new BlockPos(3, 1, 3);
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(floor.above(), Blocks.AIR);
        helper.assertEntityNotPresent(ModEntityTypes.SLAG_LEECH.get());

        var egg = ModItems.SLAG_LEECH_SPAWN_EGG.get();
        var stack = new ItemStack(egg, 2);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos clicked = helper.absolutePos(floor);
        var hit = new BlockHitResult(Vec3.atCenterOf(clicked).add(0, 0.5, 0), Direction.UP, clicked, false);
        var result = egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));

        helper.assertTrue(result.consumesAction(), "Using the spawn egg on stone must consume the interaction");
        helper.assertTrue(stack.getCount() == 1, "Spawning a leech must consume exactly one egg in survival");
        helper.assertEntitiesPresent(ModEntityTypes.SLAG_LEECH.get(), 1);
        helper.assertEntityPresent(ModEntityTypes.SLAG_LEECH.get(), floor.above());
        helper.succeed();
    }

    @GameTest(template = FLOOR)
    public static void spawnEggAppearsInVanillaSpawnEggsTab(GameTestHelper helper) {
        var level = helper.getLevel();
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.getOrThrow(CreativeModeTabs.SPAWN_EGGS);
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), false, level.registryAccess()));

        long matches = tab.getDisplayItems().stream().filter(stack -> stack.is(ModItems.SLAG_LEECH_SPAWN_EGG.get())).count();
        helper.assertTrue(matches == 1, "The vanilla Spawn Eggs tab must display exactly one Slag Leech Spawn Egg entry");
        helper.succeed();
    }
}

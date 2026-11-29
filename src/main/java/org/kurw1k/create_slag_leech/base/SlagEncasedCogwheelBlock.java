package org.kurw1k.create_slag_leech.base;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.SimpleKineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.encased.EncasedCogwheelBlock;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import org.kurw1k.create_slag_leech.index.ModBlockEntityTypes;
import org.kurw1k.create_slag_leech.index.ModBlocks;

public class SlagEncasedCogwheelBlock extends EncasedCogwheelBlock implements ProperWaterloggedBlock {
    public SlagEncasedCogwheelBlock(Properties properties, boolean large) {
        super(properties, large, ModBlocks.SLAG_CASING);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BlockStateProperties.WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withWater(super.getStateForPlacement(context), context);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return fluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        updateWater(level, state, pos);
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    public BlockState stateForEncasing(BlockState cog, Level level, BlockPos pos) {
        Direction.Axis axis = cog.getValue(AXIS);
        return defaultBlockState().setValue(AXIS, axis)
                .setValue(BlockStateProperties.WATERLOGGED, cog.getValue(BlockStateProperties.WATERLOGGED))
                .setValue(TOP_SHAFT, connectsToShaft(level, pos, Direction.get(Direction.AxisDirection.POSITIVE, axis)))
                .setValue(BOTTOM_SHAFT, connectsToShaft(level, pos, Direction.get(Direction.AxisDirection.NEGATIVE, axis)));
    }

    private static boolean connectsToShaft(Level level, BlockPos pos, Direction face) {
        BlockPos neighborPos = pos.relative(face);
        BlockState neighbor = level.getBlockState(neighborPos);
        return neighbor.getBlock() instanceof IRotate rotate
                && rotate.hasShaftTowards(level, neighborPos, neighbor, face.getOpposite());
    }

    @Override
    public void handleEncasing(BlockState cog, Level level, BlockPos pos, ItemStack stack, Player player,
                               InteractionHand hand, BlockHitResult hit) {
        KineticBlockEntity.switchToBlockState(level, pos, stateForEncasing(cog, level, pos));
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        BlockPos pos = context.getClickedPos();
        BlockState cog = (isLarge ? AllBlocks.LARGE_COGWHEEL : AllBlocks.COGWHEEL).getDefaultState()
                .setValue(AXIS, state.getValue(AXIS))
                .setValue(BlockStateProperties.WATERLOGGED, state.getValue(BlockStateProperties.WATERLOGGED));
        KineticBlockEntity.switchToBlockState(level, pos, cog);
        if (level.getBlockState(pos) != cog) {
            return InteractionResult.FAIL;
        }
        level.levelEvent(2001, pos, Block.getId(state));
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockEntityType<? extends SimpleKineticBlockEntity> getBlockEntityType() {
        return (isLarge ? ModBlockEntityTypes.SLAG_ENCASED_LARGE_COGWHEEL : ModBlockEntityTypes.SLAG_ENCASED_COGWHEEL).get();
    }
}

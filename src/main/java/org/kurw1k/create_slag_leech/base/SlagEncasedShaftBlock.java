package org.kurw1k.create_slag_leech.base;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.AbstractEncasedShaftBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntity;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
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
import org.kurw1k.create_slag_leech.index.ModBlockEntityTypes;

public class SlagEncasedShaftBlock extends AbstractEncasedShaftBlock
        implements IBE<BracketedKineticBlockEntity>, ProperWaterloggedBlock {

    public SlagEncasedShaftBlock(Properties properties) {
        super(properties);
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

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        BlockPos pos = context.getClickedPos();
        BlockState shaft = AllBlocks.SHAFT.getDefaultState()
                .setValue(AXIS, state.getValue(AXIS))
                .setValue(BlockStateProperties.WATERLOGGED, state.getValue(BlockStateProperties.WATERLOGGED));
        KineticBlockEntity.switchToBlockState(level, pos, shaft);
        if (level.getBlockState(pos) != shaft) {
            return InteractionResult.FAIL;
        }
        // Like Create's encased shafts, the removed casing is not refunded.
        level.levelEvent(2001, pos, Block.getId(state));
        return InteractionResult.CONSUME;
    }

    @Override
    public Class<BracketedKineticBlockEntity> getBlockEntityClass() {
        return BracketedKineticBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends BracketedKineticBlockEntity> getBlockEntityType() {
        return ModBlockEntityTypes.SLAG_ENCASED_SHAFT.get();
    }
}

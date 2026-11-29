package org.kurw1k.create_slag_leech.index;

import com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.SimpleKineticBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.base.CompressionCupBlockEntity;

public class ModBlockEntityTypes {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateSlagLeech.MOD_ID);

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BracketedKineticBlockEntity>> SLAG_ENCASED_SHAFT =
            BLOCK_ENTITIES.register("slag_encased_shaft",
                    () -> BlockEntityType.Builder.<BracketedKineticBlockEntity>of(
                            (pos, state) -> new BracketedKineticBlockEntity(ModBlockEntityTypes.SLAG_ENCASED_SHAFT.get(), pos, state),
                            ModBlocks.SLAG_ENCASED_SHAFT.get()
                    ).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SimpleKineticBlockEntity>> SLAG_ENCASED_COGWHEEL =
            BLOCK_ENTITIES.register("slag_encased_cogwheel",
                    () -> BlockEntityType.Builder.<SimpleKineticBlockEntity>of(
                            (pos, state) -> new SimpleKineticBlockEntity(ModBlockEntityTypes.SLAG_ENCASED_COGWHEEL.get(), pos, state),
                            ModBlocks.SLAG_ENCASED_COGWHEEL.get()
                    ).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SimpleKineticBlockEntity>> SLAG_ENCASED_LARGE_COGWHEEL =
            BLOCK_ENTITIES.register("slag_encased_large_cogwheel",
                    () -> BlockEntityType.Builder.<SimpleKineticBlockEntity>of(
                            (pos, state) -> new SimpleKineticBlockEntity(ModBlockEntityTypes.SLAG_ENCASED_LARGE_COGWHEEL.get(), pos, state),
                            ModBlocks.SLAG_ENCASED_LARGE_COGWHEEL.get()
                    ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompressionCupBlockEntity>> COMPRESSION_CUP =
            BLOCK_ENTITIES.register("compression_cup",
                    () -> BlockEntityType.Builder.of(CompressionCupBlockEntity::new, ModBlocks.COMPRESSION_CUP.get()).build(null));

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }
}
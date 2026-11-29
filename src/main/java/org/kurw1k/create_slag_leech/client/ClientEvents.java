package org.kurw1k.create_slag_leech.client;

import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual;
import com.simibubi.create.content.kinetics.simpleRelays.encased.EncasedCogRenderer;
import com.simibubi.create.content.kinetics.simpleRelays.encased.EncasedCogVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.client.model.SlagLeechModel;
import org.kurw1k.create_slag_leech.client.renderer.SlagLeechRenderer;
import org.kurw1k.create_slag_leech.index.ModBlockEntityTypes;
import org.kurw1k.create_slag_leech.index.ModEntityTypes;

@EventBusSubscriber(modid = CreateSlagLeech.MOD_ID, value = Dist.CLIENT)
public class ClientEvents {

    // Слой модели для моба Slag Leech
    public static final ModelLayerLocation SLAG_LEECH_LAYER =
            new ModelLayerLocation(
                    ResourceLocation.fromNamespaceAndPath(CreateSlagLeech.MOD_ID, "slag_leech"), "main");

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SLAG_LEECH_LAYER, SlagLeechModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerVisuals(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            SimpleBlockEntityVisualizer.builder(ModBlockEntityTypes.SLAG_ENCASED_SHAFT.get())
                    .factory(SingleAxisRotatingVisual::shaft)
                    .apply();
            SimpleBlockEntityVisualizer.builder(ModBlockEntityTypes.SLAG_ENCASED_COGWHEEL.get())
                    .factory(EncasedCogVisual::small)
                    .apply();
            SimpleBlockEntityVisualizer.builder(ModBlockEntityTypes.SLAG_ENCASED_LARGE_COGWHEEL.get())
                    .factory(EncasedCogVisual::large)
                    .apply();
        });
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // Регистрация рендерера для зашитого вала
        event.registerBlockEntityRenderer(
                ModBlockEntityTypes.SLAG_ENCASED_SHAFT.get(),
                ShaftRenderer::new
        );
        event.registerBlockEntityRenderer(ModBlockEntityTypes.SLAG_ENCASED_COGWHEEL.get(), EncasedCogRenderer::small);
        event.registerBlockEntityRenderer(ModBlockEntityTypes.SLAG_ENCASED_LARGE_COGWHEEL.get(), EncasedCogRenderer::large);

        // Регистрация рендерера для нашего моба
        event.registerEntityRenderer(
                ModEntityTypes.SLAG_LEECH.get(),
                SlagLeechRenderer::new
        );
    }
}
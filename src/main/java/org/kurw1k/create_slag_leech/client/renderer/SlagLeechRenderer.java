package org.kurw1k.create_slag_leech.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.kurw1k.create_slag_leech.CreateSlagLeech;
import org.kurw1k.create_slag_leech.client.ClientEvents;
import org.kurw1k.create_slag_leech.client.model.SlagLeechModel;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;

public class SlagLeechRenderer extends MobRenderer<SlagLeechEntity, SlagLeechModel<SlagLeechEntity>> {
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(CreateSlagLeech.MOD_ID, "textures/entity/slag_leech.png");

    public SlagLeechRenderer(EntityRendererProvider.Context context) {
        super(context, new SlagLeechModel<>(context.bakeLayer(ClientEvents.SLAG_LEECH_LAYER)), 0.32F);
        addLayer(new LootLayer(this, context.getItemRenderer()));
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull SlagLeechEntity entity) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(@NotNull SlagLeechEntity entity, @NotNull Frustum camera,
                                double camX, double camY, double camZ) {
        return !entity.isCamouflaged() && super.shouldRender(entity, camera, camX, camY, camZ);
    }

    @Override
    protected float getShadowRadius(@NotNull SlagLeechEntity entity) {
        return entity.isCamouflaged() ? 0.0F : super.getShadowRadius(entity);
    }

    @Override
    public void render(@NotNull SlagLeechEntity entity, float entityYaw, float partialTicks,
                       @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight) {
        if (!entity.isCamouflaged()) {
            super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        }
    }

    private static class LootLayer extends RenderLayer<SlagLeechEntity, SlagLeechModel<SlagLeechEntity>> {
        private static final int ORBIT_PERIOD = 140;
        private static final float ORBIT_RADIUS = 0.16F;
        private static final float PREVIEW_HEIGHT = 0.086F;
        private final ItemRenderer itemRenderer;

        LootLayer(SlagLeechRenderer parent, ItemRenderer itemRenderer) {
            super(parent);
            this.itemRenderer = itemRenderer;
        }

        @Override
        public void render(@NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight,
                           @NotNull SlagLeechEntity entity, float limbSwing, float limbSwingAmount, float partialTick,
                           float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) return;

            long tick = Math.floorMod(entity.level().getGameTime() + entity.getId(), ORBIT_PERIOD);
            float angle = (tick + partialTick) * Mth.TWO_PI / ORBIT_PERIOD;
            for (int index = 0; index < 2; index++) {
                ItemStack loot = entity.getDisplayedLoot(index);
                if (loot.isEmpty()) continue;

                var model = itemRenderer.getModel(loot, entity.level(), null, 0);
                boolean depth = model.isGui3d();
                float width = depth ? 0.34F : 0.24F;

                poseStack.pushPose();
                // Layers start in the living model's upside-down space.
                poseStack.translate(0.0F, SlagLeechModel.BASE_Y - PREVIEW_HEIGHT, 0.0F);
                poseStack.scale(-1.0F, -1.0F, 1.0F);
                poseStack.mulPose(Axis.YP.rotation(angle + index * Mth.PI));
                poseStack.translate(ORBIT_RADIUS, 0.0F, 0.0F);
                // Compress world up before tilting the item, so blocks cannot stand tall either.
                poseStack.scale(width, 0.036F, width);
                poseStack.mulPose(Axis.XP.rotationDegrees(depth ? -28.0F : -90.0F));
                itemRenderer.render(loot, ItemDisplayContext.FIXED, false, poseStack, buffer,
                        packedLight, OverlayTexture.NO_OVERLAY, model);
                poseStack.popPose();
            }
        }
    }
}

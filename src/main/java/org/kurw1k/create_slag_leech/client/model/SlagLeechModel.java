package org.kurw1k.create_slag_leech.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;

public class SlagLeechModel<T extends SlagLeechEntity> extends EntityModel<T> {
    public static final float BASE_Y = 1.5F;
    private static final int BREATH_PERIOD = 52;
    private final ModelPart puddle;

    public SlagLeechModel(ModelPart root) {
        puddle = root.getChild("puddle");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        CubeListBuilder puddle = CubeListBuilder.create();
        // Each {left, width} scanline has its own two face rows in the texture atlas.
        int[][] footprint = {
                {-3, 4}, {-4, 7}, {-5, 10}, {-4, 10}, {-5, 11}, {-6, 11}, {-6, 11},
                {-5, 11}, {-6, 12}, {-5, 10}, {-5, 9}, {-3, 7}, {-1, 3}
        };
        for (int row = 0; row < footprint.length; row++) {
            puddle.texOffs(1, row * 4 + 1)
                    .addBox(footprint[row][0], -1.0F, row - 6, footprint[row][1], 1.0F, 1.0F);
        }
        mesh.getRoot().addOrReplaceChild("puddle", puddle, PartPose.offset(0.0F, BASE_Y * 16.0F, 0.0F));
        return LayerDefinition.create(mesh, 32, 64);
    }

    @Override
    public void setupAnim(@NotNull T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        applyPose(ageInTicks, limbSwing, Mth.clamp(limbSwingAmount * 1.7F, 0.0F, 1.0F));
    }

    public void setIdlePose(double ageInTicks) {
        applyPose(ageInTicks, 0.0F, 0.0F);
    }

    private void applyPose(double ageInTicks, float limbSwing, float crawlAmount) {
        float breath = Mth.sin((float) (ageInTicks % BREATH_PERIOD) * Mth.TWO_PI / BREATH_PERIOD);
        float stride = Mth.cos(limbSwing * 0.95F);
        puddle.xScale = 1.0F + Mth.lerp(crawlAmount, 0.026F * breath, -0.095F * stride);
        puddle.zScale = 1.0F + Mth.lerp(crawlAmount, 0.032F * breath, 0.040F + 0.185F * stride);
    }

    @Override
    public void renderToBuffer(@NotNull PoseStack poseStack, @NotNull VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay, int color) {
        puddle.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}

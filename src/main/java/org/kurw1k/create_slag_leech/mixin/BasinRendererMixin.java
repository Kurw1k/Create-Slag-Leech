package org.kurw1k.create_slag_leech.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.kurw1k.create_slag_leech.base.BasinTrapBehaviour;
import org.kurw1k.create_slag_leech.client.ClientEvents;
import org.kurw1k.create_slag_leech.client.model.SlagLeechModel;
import org.kurw1k.create_slag_leech.client.renderer.SlagLeechRenderer;
import org.kurw1k.create_slag_leech.entity.SlagLeechEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BasinRenderer.class, remap = false)
abstract class BasinRendererMixin {
    @Unique private SlagLeechModel<SlagLeechEntity> slagLeech$puddle;
    @Unique private ItemStack slagLeech$ingot;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void slagLeech$bakeCaptive(BlockEntityRendererProvider.Context context, CallbackInfo ci) {
        slagLeech$puddle = new SlagLeechModel<>(context.bakeLayer(ClientEvents.SLAG_LEECH_LAYER));
        slagLeech$ingot = new ItemStack(AllItems.BRASS_INGOT.get());
    }

    @Inject(method = "renderSafe(Lcom/simibubi/create/content/processing/basin/BasinBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At("RETURN"))
    private void slagLeech$renderCaptive(BasinBlockEntity basin, float partialTick, PoseStack poseStack,
                                        MultiBufferSource buffer, int light, int overlay, CallbackInfo ci) {
        BasinTrapBehaviour trap = BasinTrapBehaviour.get(basin);
        if (trap == null || !trap.isCaptiveVisible()) return;

        // Та же высота жидкости, что у чаши Create: лужу видно даже при заполнении после захвата.
        float fill = Mth.clamp(basin.getTotalFluidUnits(partialTick) / 2000F, 0F, 1F);
        float height = 0.13F + 0.75F * (1F - (1F - fill) * (1F - fill));
        var level = basin.getLevel();
        slagLeech$puddle.setIdlePose(level == null ? 0.0D : level.getGameTime() + (double) partialTick);
        var texture = SlagLeechRenderer.TEXTURE;
        poseStack.pushPose();
        poseStack.translate(0.5D, height, 0.5D);
        poseStack.scale(-0.9F, -1F, 0.9F);
        poseStack.translate(0, -SlagLeechModel.BASE_Y, 0);
        slagLeech$puddle.renderToBuffer(poseStack, buffer.getBuffer(slagLeech$puddle.renderType(texture)), light, overlay, -1);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(0.58D, height + 0.085D, 0.53D);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90));
        poseStack.mulPose(Axis.ZP.rotationDegrees(24));
        poseStack.scale(0.36F, 0.36F, 0.36F);
        Minecraft.getInstance().getItemRenderer().renderStatic(slagLeech$ingot, ItemDisplayContext.FIXED,
                light, overlay, poseStack, buffer, level, 0);
        poseStack.popPose();
    }
}

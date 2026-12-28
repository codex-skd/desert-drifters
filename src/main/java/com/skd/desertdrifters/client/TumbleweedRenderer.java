// Derived from Tumbleweed by konwboj (LGPL v3), modified for NeoForge 1.21.1 by Stalking Dragons, 2026-12-23.
package com.skd.desertdrifters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.skd.desertdrifters.DesertDrifters;
import com.skd.desertdrifters.entity.TumbleweedEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.EntityHitResult;
import org.joml.Quaternionf;

public class TumbleweedRenderer extends EntityRenderer<TumbleweedEntity> {

    public static final ModelLayerLocation MAIN_LAYER = new ModelLayerLocation(DesertDrifters.id("tumbleweed"), "main");
    private static final ResourceLocation TEXTURE = DesertDrifters.id("textures/entity/tumbleweed.png");
    private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(TEXTURE);

    private final TumbleweedModel model;
    private final Quaternionf tempQuat = new Quaternionf();

    public TumbleweedRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new TumbleweedModel(context.bakeLayer(MAIN_LAYER));
        this.shadowRadius = 0.4f;
        this.shadowStrength = 0.8f;
    }

    @Override
    public void render(TumbleweedEntity entity, float entityYaw, float partialTicks, PoseStack matrixStack, MultiBufferSource bufferIn, int packedLightIn) {
        // Clamped because a negative alpha would wrap around to nearly opaque when packed into the ARGB int.
        float alpha = Mth.clamp(1f - entity.fadeProgress / (float) TumbleweedEntity.FADE_TIME, 0f, 1f);
        this.shadowStrength = alpha * 0.7f;
        this.shadowRadius = entity.getBbWidth() * 0.5f;

        matrixStack.pushPose();

        float size = 1.0f + entity.getSize() / 8f;
        float stretch = Mth.lerp(partialTicks, entity.prevStretch, entity.stretch);

        matrixStack.translate(0, entity.getBbHeight() * 0.3f, 0);
        matrixStack.scale(size, size, size);
        matrixStack.scale(1, stretch, 1);

        matrixStack.mulPose(entity.prevQuat.slerp(entity.quat, partialTicks, tempQuat));

        matrixStack.mulPose(Axis.XP.rotationDegrees(entity.rotOffsetX));
        matrixStack.mulPose(Axis.YP.rotationDegrees(entity.rotOffsetY));
        matrixStack.mulPose(Axis.ZP.rotationDegrees(entity.rotOffsetZ));

        VertexConsumer buf = bufferIn.getBuffer(RENDER_TYPE);

        this.model.renderToBuffer(
            matrixStack,
            buf,
            packedLightIn,
            OverlayTexture.NO_OVERLAY,
            FastColor.ARGB32.colorFromFloat(alpha, 1.0f, 1.0f, 1.0f)
        );

        matrixStack.popPose();

        super.render(entity, entityYaw, partialTicks, matrixStack, bufferIn, packedLightIn);
    }

    @Override
    protected boolean shouldShowName(TumbleweedEntity entity) {
        return entity.hasCustomName() &&
                (entity.shouldShowName() || Minecraft.getInstance().hitResult instanceof EntityHitResult hit && hit.getEntity() == entity);
    }

    @Override
    public ResourceLocation getTextureLocation(TumbleweedEntity entity) {
        return TEXTURE;
    }
}

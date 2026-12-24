package com.weakystar.theempress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.weakystar.theempress.entity.projectile.EtherealLance;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.List;

public class EtherealLanceRenderer extends EntityRenderer<EtherealLance> {
    private static final float THICKNESS = 0.05F;
    private static final float WARNING_WIDTH = 0.12F;
    /** Past this distance the side walls are too small to see, so only the flat faces are drawn. */
    private static final double FULL_DETAIL_DISTANCE = 16.0;
    private ExtrudedSprite sprite;

    public EtherealLanceRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EtherealLance lance, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        if (sprite == null) {
            sprite = ExtrudedSprite.load(Vfx.ETHEREAL_LANCE, (float) EtherealLance.LENGTH, THICKNESS);
        }
        float age = lance.tickCount + partialTick;
        Vec3 dir = lance.getHeading();
        Vec3 here = Vfx.renderPos(lance, partialTick);
        Vec3 camera = Vfx.camera().subtract(here);
        float hue = lance.getHue();
        float size = lance.getSize();
        boolean launched = lance.isLaunched(age);

        if (!launched) {
            // Warning line along the path, pulsing brighter as launch gets close.
            float t = Mth.clamp(age / lance.getTelegraph(), 0.0F, 1.0F);
            float pulse = 0.25F + 0.35F * t + 0.15F * Mth.sin(age * 1.2F);
            int[] color = Vfx.color(hue, 0.7F, pulse);
            int[] end = Vfx.color(hue, 0.7F, 0.0F);
            Vfx.ribbon(poseStack, Vfx.buffer(buffers, Vfx.TRAIL),
                    List.of(Vec3.ZERO, dir.scale(EtherealLance.TELEGRAPH_LENGTH)),
                    new float[]{WARNING_WIDTH * size, WARNING_WIDTH * size}, new int[][]{color, end}, camera);
        } else {
            // Short streak behind it.
            float flown = (age - lance.getTelegraph()) * 2.0F;
            float length = Math.min(5.0F * size, flown);
            if (length > 0.1F) {
                Vfx.ribbon(poseStack, Vfx.buffer(buffers, Vfx.TRAIL),
                        List.of(dir.scale(0.5), dir.scale(0.5 - length)),
                        new float[]{0.5F * size, 0.0F}, new int[][]{Vfx.color(hue, 0.6F, 0.6F), Vfx.color(hue, 0.6F, 0.0F)}, camera);
            }
        }

        // The lance itself fades in while it waits, then flies.
        float brightness = launched ? 1.0F : Mth.clamp(age / 8.0F, 0.0F, 1.0F) * 0.8F;
        float fadeOut = Mth.clamp((lance.getLife() - age) / 5.0F, 0.0F, 1.0F);
        int[] color = Vfx.color(hue, 0.55F, brightness * fadeOut);
        poseStack.pushPose();
        poseStack.mulPose(new Quaternionf().rotationTo(1.0F, 0.0F, 0.0F, (float) dir.x, (float) dir.y, (float) dir.z));
        poseStack.scale(size, size, size);
        boolean full = camera.lengthSqr() < FULL_DETAIL_DISTANCE * FULL_DETAIL_DISTANCE;
        sprite.render(poseStack.last(), Vfx.buffer(buffers, Vfx.ETHEREAL_LANCE), color, full);
        poseStack.mulPose(new Quaternionf().rotationX(Mth.HALF_PI));
        sprite.render(poseStack.last(), Vfx.buffer(buffers, Vfx.ETHEREAL_LANCE), color, full);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(EtherealLance lance) {
        return Vfx.ETHEREAL_LANCE;
    }
}

package com.weakystar.theempress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.weakystar.theempress.entity.projectile.EverlastingRainbow;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class EverlastingRainbowRenderer extends EntityRenderer<EverlastingRainbow> {
    private static final int TRAIL_STEPS = 40;

    public EverlastingRainbowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EverlastingRainbow rainbow, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        float age = rainbow.tickCount + partialTick;
        float hue = rainbow.getHue();
        float size = rainbow.getSize();
        float fade = Mth.clamp((rainbow.getLife() - age) / 10.0F, 0.0F, 1.0F) * Mth.clamp(age / 4.0F, 0.0F, 1.0F);
        Vec3 here = Vfx.renderPos(rainbow, partialTick);
        Vec3 head = rainbow.at(age);

        // Rainbow-colored ribbon over the path it just took.
        int steps = Math.min(TRAIL_STEPS, (int) age);
        if (steps >= 2) {
            List<Vec3> points = new ArrayList<>();
            float[] widths = new float[steps + 1];
            int[][] colors = new int[steps + 1][];
            for (int i = 0; i <= steps; i++) {
                float k = (float) i / TRAIL_STEPS;
                points.add(rainbow.at(age - i * (float) EverlastingRainbow.TRAIL_TICKS / TRAIL_STEPS).subtract(here));
                widths[i] = EverlastingRainbow.TRAIL_WIDTH * size * (1.0F - k * 0.8F);
                colors[i] = Vfx.color(rainbow.isEnraged() ? hue : hue + k * 0.6F, 0.85F, (1.0F - k) * 0.8F * fade);
            }
            Vfx.ribbon(poseStack, Vfx.buffer(buffers, Vfx.TRAIL), points, widths, colors, Vfx.camera().subtract(here));
        }

        poseStack.pushPose();
        Vec3 offset = head.subtract(here);
        poseStack.translate(offset.x, offset.y, offset.z);
        // The star is 70% of its texture's width, so this makes it reach the hit radius.
        float star = (float) EverlastingRainbow.HEAD_RADIUS * 2.0F / 0.7F * size;
        Vfx.billboard(poseStack, buffers, Vfx.GLOW, star * 1.1F, 0.0F, Vfx.color(hue, 0.8F, 0.4F * fade));
        Vfx.billboard(poseStack, buffers, Vfx.RAINBOW_STAR, star, age * 0.15F, Vfx.color(hue, 0.3F, fade));
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(EverlastingRainbow rainbow) {
        return Vfx.RAINBOW_STAR;
    }
}

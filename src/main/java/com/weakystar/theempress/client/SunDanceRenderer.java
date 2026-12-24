package com.weakystar.theempress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.weakystar.theempress.entity.projectile.SunDanceBeam;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class SunDanceRenderer extends EntityRenderer<SunDanceBeam> {
    private static final int PLANES = 3;

    public SunDanceRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SunDanceBeam beam, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        float age = beam.tickCount + partialTick;
        float scale = beam.scale(age);
        if (scale <= 0.0F) {
            return;
        }
        Vec3 dir = beam.direction(age);
        float length = (float) SunDanceBeam.LENGTH * scale;
        float width = (float) SunDanceBeam.WIDTH * beam.getSize() * scale;
        float hue = beam.getHue();
        VertexConsumer vc = Vfx.buffer(buffers, Vfx.SUN_DANCE);

        poseStack.pushPose();
        poseStack.mulPose(new Quaternionf().rotationTo(1.0F, 0.0F, 0.0F, (float) dir.x, (float) dir.y, (float) dir.z));
        // Crossed planes so the ray has body from every side, plus a pale core.
        for (int i = 0; i < PLANES; i++) {
            poseStack.pushPose();
            poseStack.mulPose(new Quaternionf().rotationX(i * Mth.PI / PLANES + age * 0.05F));
            plane(poseStack.last(), vc, length, width, Vfx.color(hue, 0.85F, 0.75F * scale));
            plane(poseStack.last(), vc, length * 0.95F, width * 0.35F, Vfx.color(hue, 0.15F, 0.8F * scale));
            poseStack.popPose();
        }
        poseStack.popPose();
        Vfx.billboard(poseStack, buffers, Vfx.GLOW, 3.0F * scale, 0.0F, Vfx.color(hue, 0.5F, 0.3F * scale));
    }

    private static void plane(PoseStack.Pose pose, VertexConsumer vc, float length, float width, int[] color) {
        float h = width * 0.5F;
        Vfx.quad(vc, pose, new Vector3f(0, h, 0), new Vector3f(0, -h, 0), new Vector3f(length, -h, 0), new Vector3f(length, h, 0),
                0.0F, 0.0F, 1.0F, 1.0F, color, color);
    }

    @Override
    public ResourceLocation getTextureLocation(SunDanceBeam beam) {
        return Vfx.SUN_DANCE;
    }
}

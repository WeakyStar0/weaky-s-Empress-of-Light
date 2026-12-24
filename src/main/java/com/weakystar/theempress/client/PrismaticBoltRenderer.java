package com.weakystar.theempress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.weakystar.theempress.entity.projectile.PrismaticBolt;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class PrismaticBoltRenderer extends EntityRenderer<PrismaticBolt> {
    private static final float CORE_LENGTH = 0.55F;
    private static final float CORE_RADIUS = 0.28F;
    /** The streak in the halo texture is 58% of its height, so this makes it reach the hit radius. */
    private static final float HALO = (float) PrismaticBolt.RADIUS * 2.0F / 0.58F;

    public PrismaticBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(PrismaticBolt bolt, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        float age = bolt.tickCount + partialTick;
        float hue = bolt.getHue();
        float size = bolt.getSize();
        float fade = Mth.clamp((bolt.getLife() - age) / 5.0F, 0.0F, 1.0F) * Mth.clamp(age / 3.0F, 0.0F, 1.0F);
        Vec3 here = Vfx.renderPos(bolt, partialTick);

        // Trail through the last few positions.
        List<Vec3> points = new ArrayList<>();
        points.add(Vec3.ZERO);
        for (Vec3 p : bolt.trail) {
            points.add(p.subtract(here));
        }
        if (points.size() >= 2) {
            int n = points.size();
            float[] widths = new float[n];
            int[][] colors = new int[n][];
            for (int i = 0; i < n; i++) {
                float k = 1.0F - (float) i / (n - 1);
                widths[i] = 0.5F * size * k;
                colors[i] = Vfx.color(hue, 0.8F, 0.7F * k * fade);
            }
            Vfx.ribbon(poseStack, Vfx.buffer(buffers, Vfx.TRAIL), points, widths, colors, Vfx.camera().subtract(here));
        }

        // Halo, then a solid crystal core pointing where it flies.
        Vfx.billboard(poseStack, buffers, Vfx.PRISMATIC_BOLT, HALO * size, age * 0.2F, Vfx.color(hue, 0.85F, 0.9F * fade));
        Vfx.billboard(poseStack, buffers, Vfx.GLOW, HALO * 0.9F * size, 0.0F, Vfx.color(hue, 0.9F, 0.35F * fade));
        Vec3 v = bolt.getVelocity();
        Vec3 dir = v.lengthSqr() < 1.0E-6 ? new Vec3(0, 1, 0) : v.normalize();
        poseStack.pushPose();
        poseStack.mulPose(new Quaternionf().rotationTo(1.0F, 0.0F, 0.0F, (float) dir.x, (float) dir.y, (float) dir.z));
        poseStack.mulPose(new Quaternionf().rotationX(age * 0.3F));
        poseStack.scale(size, size, size);
        crystal(poseStack.last(), Vfx.buffer(buffers, Vfx.WHITE), Vfx.color(hue, 0.35F, fade));
        poseStack.popPose();
    }

    /** Stretched octahedron along x. */
    private static void crystal(PoseStack.Pose pose, VertexConsumer vc, int[] color) {
        Vector3f front = new Vector3f(CORE_LENGTH, 0, 0);
        Vector3f back = new Vector3f(-CORE_LENGTH * 0.6F, 0, 0);
        Vector3f[] ring = {
                new Vector3f(0, CORE_RADIUS, 0), new Vector3f(0, 0, CORE_RADIUS),
                new Vector3f(0, -CORE_RADIUS, 0), new Vector3f(0, 0, -CORE_RADIUS)};
        for (int i = 0; i < 4; i++) {
            Vector3f a = ring[i];
            Vector3f b = ring[(i + 1) % 4];
            Vfx.quad(vc, pose, front, a, b, b, 0, 0, 1, 1, color, color);
            Vfx.quad(vc, pose, back, b, a, a, 0, 0, 1, 1, color, color);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(PrismaticBolt bolt) {
        return Vfx.PRISMATIC_BOLT;
    }
}

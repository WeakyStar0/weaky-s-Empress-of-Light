package com.weakystar.theempress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.weakystar.theempress.TheEmpress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * Drawing helpers for her glowing effects. Everything is drawn additively (like RenderType.eyes, see VfxRenderType):
 * textures are white or grey and get their color from the vertex color, so "dimmer" means darker color.
 * Flat pieces are drawn on both sides because that render type culls back faces.
 */
public final class Vfx {
    public static final ResourceLocation WHITE = tex("white");
    public static final ResourceLocation GLOW = tex("glow");
    public static final ResourceLocation TRAIL = tex("trail");
    public static final ResourceLocation PRISMATIC_BOLT = tex("prismatic_bolt");
    public static final ResourceLocation ETHEREAL_LANCE = tex("ethereal_lance");
    public static final ResourceLocation SUN_DANCE = tex("sun_dance");
    public static final ResourceLocation RAINBOW_STAR = tex("rainbow_star");

    private Vfx() {
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, "textures/vfx/" + name + ".png");
    }

    public static VertexConsumer buffer(MultiBufferSource buffers, ResourceLocation texture) {
        return buffers.getBuffer(VfxRenderType.glow(texture));
    }

    /** Hue/saturation color scaled by brightness, as 0-255 RGB. */
    public static int[] color(float hue, float saturation, float brightness) {
        int rgb = Mth.hsvToRgb(hue - Mth.floor(hue), Mth.clamp(saturation, 0.0F, 1.0F), 1.0F);
        float b = Mth.clamp(brightness, 0.0F, 1.0F);
        return new int[]{(int) (((rgb >> 16) & 0xFF) * b), (int) (((rgb >> 8) & 0xFF) * b), (int) ((rgb & 0xFF) * b)};
    }

    public static Vec3 renderPos(Entity entity, float partialTick) {
        return new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
    }

    public static Vec3 camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    public static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int[] c) {
        vc.addVertex(pose, x, y, z)
                .setColor(c[0], c[1], c[2], 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** Quad a-b-c-d with a=(u0,v0), b=(u0,v1), c=(u1,v1), d=(u1,v0), drawn on both sides. */
    public static void quad(VertexConsumer vc, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                            float u0, float v0, float u1, float v1, int[] colorA, int[] colorB) {
        vertex(vc, pose, a.x, a.y, a.z, u0, v0, colorA);
        vertex(vc, pose, b.x, b.y, b.z, u0, v1, colorA);
        vertex(vc, pose, c.x, c.y, c.z, u1, v1, colorB);
        vertex(vc, pose, d.x, d.y, d.z, u1, v0, colorB);

        vertex(vc, pose, d.x, d.y, d.z, u1, v0, colorB);
        vertex(vc, pose, c.x, c.y, c.z, u1, v1, colorB);
        vertex(vc, pose, b.x, b.y, b.z, u0, v1, colorA);
        vertex(vc, pose, a.x, a.y, a.z, u0, v0, colorA);
    }

    /** Camera-facing square at the current pose origin, turned by roll (radians). */
    public static void billboard(PoseStack poseStack, MultiBufferSource buffers, ResourceLocation texture, float size, float roll, int[] color) {
        poseStack.pushPose();
        poseStack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        poseStack.mulPose(new Quaternionf().rotationZ(roll));
        float h = size * 0.5F;
        quad(buffer(buffers, texture), poseStack.last(),
                new Vector3f(-h, h, 0), new Vector3f(-h, -h, 0), new Vector3f(h, -h, 0), new Vector3f(h, h, 0),
                0.0F, 0.0F, 1.0F, 1.0F, color, color);
        poseStack.popPose();
    }

    /** Screen-space angle (radians) of a world direction, for lining billboards up with movement. */
    public static float screenAngle(Vec3 direction) {
        Quaternionf inverse = new Quaternionf(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation()).conjugate();
        Vector3f local = inverse.transform(new Vector3f((float) direction.x, (float) direction.y, (float) direction.z));
        return (float) Math.atan2(local.y, local.x);
    }

    /**
     * Camera-facing strip through points (relative to the pose origin). Widths and colors per point.
     * camera is the camera position relative to the pose origin.
     */
    public static void ribbon(PoseStack poseStack, VertexConsumer vc, List<Vec3> points, float[] widths, int[][] colors, Vec3 camera) {
        int n = points.size();
        if (n < 2) {
            return;
        }
        Vector3f[] left = new Vector3f[n];
        Vector3f[] right = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            Vec3 p = points.get(i);
            Vec3 tangent = points.get(Math.min(n - 1, i + 1)).subtract(points.get(Math.max(0, i - 1)));
            Vec3 side = tangent.cross(camera.subtract(p));
            if (side.lengthSqr() < 1.0E-8) {
                side = new Vec3(0, 1, 0);
            }
            side = side.normalize().scale(widths[i] * 0.5);
            left[i] = new Vector3f((float) (p.x - side.x), (float) (p.y - side.y), (float) (p.z - side.z));
            right[i] = new Vector3f((float) (p.x + side.x), (float) (p.y + side.y), (float) (p.z + side.z));
        }
        PoseStack.Pose pose = poseStack.last();
        for (int i = 0; i < n - 1; i++) {
            float u0 = (float) i / (n - 1);
            float u1 = (float) (i + 1) / (n - 1);
            quad(vc, pose, left[i], right[i], right[i + 1], left[i + 1], u0, 0.0F, u1, 1.0F, colors[i], colors[i + 1]);
        }
    }
}

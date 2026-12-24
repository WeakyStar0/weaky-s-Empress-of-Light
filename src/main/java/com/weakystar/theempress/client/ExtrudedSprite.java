package com.weakystar.theempress.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.weakystar.theempress.TheEmpress;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A flat sprite given thickness, the way Minecraft gives items depth: front, back, and a side wall
 * along every edge between see-through and solid pixels. Built once from the texture's alpha.
 * Local space: x runs along the sprite's width from 0 to length, y is centered, z is the thickness.
 */
public final class ExtrudedSprite {
    private record Face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1) {
    }

    private final List<Face> faces;

    private ExtrudedSprite(List<Face> faces) {
        this.faces = faces;
    }

    /** With full=false only the flat front and back are drawn, for far away copies. */
    public void render(PoseStack.Pose pose, VertexConsumer vc, int[] color, boolean full) {
        int count = full ? faces.size() : Math.min(2, faces.size());
        for (int i = 0; i < count; i++) {
            Face f = faces.get(i);
            Vfx.quad(vc, pose, f.a, f.b, f.c, f.d, f.u0, f.v0, f.u1, f.v1, color, color);
        }
    }

    public static ExtrudedSprite load(ResourceLocation texture, float length, float thickness) {
        List<Face> faces = new ArrayList<>();
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty()) {
            return new ExtrudedSprite(faces);
        }
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            build(image, length, thickness, faces);
        } catch (Exception e) {
            TheEmpress.LOGGER.warn("Couldn't read {} for its 3D shape", texture, e);
        }
        return new ExtrudedSprite(faces);
    }

    private static void build(NativeImage image, float length, float thickness, List<Face> faces) {
        int w = image.getWidth();
        int h = image.getHeight();
        boolean[][] solid = new boolean[w][h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                solid[x][y] = ((image.getPixelRGBA(x, y) >>> 24) & 0xFF) > 16;
            }
        }
        float px = length / w;
        float half = h * px * 0.5F;
        float z0 = -thickness * 0.5F;
        float z1 = thickness * 0.5F;

        // Front and back: the whole sprite. See-through pixels are black, so they add nothing.
        faces.add(new Face(new Vector3f(0, half, z1), new Vector3f(0, -half, z1), new Vector3f(length, -half, z1), new Vector3f(length, half, z1), 0, 0, 1, 1));
        faces.add(new Face(new Vector3f(0, half, z0), new Vector3f(0, -half, z0), new Vector3f(length, -half, z0), new Vector3f(length, half, z0), 0, 0, 1, 1));

        // Top and bottom walls, merged along each row.
        for (int y = 0; y < h; y++) {
            for (int dir = -1; dir <= 1; dir += 2) {
                int x = 0;
                while (x < w) {
                    if (!edge(solid, x, y, 0, dir)) {
                        x++;
                        continue;
                    }
                    int start = x;
                    while (x < w && edge(solid, x, y, 0, dir)) {
                        x++;
                    }
                    float yy = half - (dir < 0 ? y : y + 1) * px;
                    float v = (y + 0.5F) / h;
                    faces.add(new Face(new Vector3f(start * px, yy, z1), new Vector3f(start * px, yy, z0),
                            new Vector3f(x * px, yy, z0), new Vector3f(x * px, yy, z1),
                            (float) start / w, v, (float) x / w, v));
                }
            }
        }
        // Left and right walls, merged along each column.
        for (int x = 0; x < w; x++) {
            for (int dir = -1; dir <= 1; dir += 2) {
                int y = 0;
                while (y < h) {
                    if (!edge(solid, x, y, dir, 0)) {
                        y++;
                        continue;
                    }
                    int start = y;
                    while (y < h && edge(solid, x, y, dir, 0)) {
                        y++;
                    }
                    float xx = (dir < 0 ? x : x + 1) * px;
                    float u = (x + 0.5F) / w;
                    faces.add(new Face(new Vector3f(xx, half - start * px, z1), new Vector3f(xx, half - start * px, z0),
                            new Vector3f(xx, half - y * px, z0), new Vector3f(xx, half - y * px, z1),
                            u, (float) start / h, u, (float) y / h));
                }
            }
        }
    }

    /** Solid pixel whose neighbour in direction (dx, dy) is see-through or outside. */
    private static boolean edge(boolean[][] solid, int x, int y, int dx, int dy) {
        if (!solid[x][y]) {
            return false;
        }
        int nx = x + dx;
        int ny = y + dy;
        return nx < 0 || ny < 0 || nx >= solid.length || ny >= solid[0].length || !solid[nx][ny];
    }
}

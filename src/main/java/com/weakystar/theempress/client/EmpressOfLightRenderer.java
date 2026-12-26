package com.weakystar.theempress.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.weakystar.theempress.ClientConfig;
import com.weakystar.theempress.TheEmpress;
import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public class EmpressOfLightRenderer extends GeoEntityRenderer<EmpressOfLight> {
    private static final int ORBIT_GHOSTS = 5;
    private static final float WINDUP_TURNS = 2.0F;
    private static final ResourceLocation GLOWMASK = ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, "textures/entity/empress_of_light_glowmask.png");
    /** Phase 2: hair, skirt and tendrils are gray here so the rainbow tint shows fully. Shares the phase 1 glowmask. */
    private static final ResourceLocation PHASE_TWO_TEXTURE = ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, "textures/entity/empress_of_light_phase2.png");
    private static final int NIGHT_TINT = 0xA05AFF;
    private static final int DAY_TINT = 0xFF6EC7;

    /** Faces of the model with at least one glowing pixel. The glow layer only draws these. */
    private final Set<GeoCube> glowCubes = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<GeoQuad> glowQuads = Collections.newSetFromMap(new IdentityHashMap<>());
    private BakedGeoModel glowModel;
    private boolean glowKnown;
    private boolean glowPass;
    /** RGB for the rainbow bones during the normal draw, or -1 when nothing is tinted. */
    private int tint = -1;

    public EmpressOfLightRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, "empress_of_light"), "head_look"));
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, EmpressOfLight entity, BakedGeoModel model, RenderType renderType, MultiBufferSource buffers,
                               VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
                findGlowFaces(model);
                glowPass = glowKnown;
                try {
                    super.render(poseStack, entity, model, renderType, buffers, buffer, partialTick, packedLight, packedOverlay);
                } finally {
                    glowPass = false;
                }
            }
        });
        shadowRadius = 0.8F;
    }

    // The death animation plays instead of the vanilla tip-over.
    @Override
    protected float getDeathMaxRotation(EmpressOfLight entity) {
        return 0.0F;
    }

    @Override
    public void render(EmpressOfLight entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        if (entity.isInvisible()) {
            return;
        }
        // Normal render first: it poses the bones for this frame, the afterimages reuse that pose.
        tint = entity.isPhaseTwo() ? rainbow(entity, partialTick) : -1;
        try {
            super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
        } finally {
            tint = -1;
        }

        float age = entity.tickCount + partialTick;
        Vec3 here = Vfx.renderPos(entity, partialTick);
        BakedGeoModel model = getGeoModel().getBakedModel(getGeoModel().getModelResource(entity, this));
        RenderType type = RenderType.entityTranslucentEmissive(getTextureLocation(entity));

        // Dash: a rainbow trail of copies left behind her.
        for (EmpressOfLight.Ghost ghost : entity.ghosts) {
            float since = age - ghost.tick();
            float fade = 1.0F - since / EmpressOfLight.GHOST_TICKS;
            if (since < 0.5F || fade <= 0.0F) {
                continue;
            }
            Vec3 offset = ghost.pos().subtract(here);
            ghost(entity, model, type, poseStack, buffers, partialTick, offset, ghost.tick() * 0.07F, fade * 0.6F);
        }

        // Wind-up: copies circling her while she spins.
        if (entity.getVisual() == EmpressOfLight.VISUAL_WINDUP) {
            float t = Mth.clamp((age - entity.windupStart) / entity.windupTicks(), 0.0F, 1.0F);
            float radius = 3.0F * (1.0F - t * 0.7F);
            for (int i = 0; i < ORBIT_GHOSTS; i++) {
                float angle = age * 0.35F + i * Mth.TWO_PI / ORBIT_GHOSTS;
                Vec3 offset = new Vec3(Mth.cos(angle) * radius, 0.0, Mth.sin(angle) * radius);
                ghost(entity, model, type, poseStack, buffers, partialTick, offset, (float) i / ORBIT_GHOSTS + age * 0.02F, 0.25F + 0.3F * t);
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EmpressOfLight entity) {
        return entity.isPhaseTwo() ? PHASE_TWO_TEXTURE : super.getTextureLocation(entity);
    }

    @Override
    public void preRender(PoseStack poseStack, EmpressOfLight entity, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        // The tendrils only exist in phase 2.
        model.getBone("tendrils").ifPresent(bone -> bone.setHidden(!entity.isPhaseTwo()));
        super.preRender(poseStack, entity, model, buffers, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
    }

    @Override
    public void renderRecursively(PoseStack poseStack, EmpressOfLight entity, GeoBone bone, RenderType renderType, MultiBufferSource buffers,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        // Set, not multiplied: child bones get this colour passed down and would otherwise be tinted twice.
        if (tint != -1 && !glowPass && isTinted(bone.getName())) {
            colour = (colour & 0xFF000000) | tint;
        }
        super.renderRecursively(poseStack, entity, bone, renderType, buffers, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
    }

    private static boolean isTinted(String name) {
        return name.startsWith("hair_") || name.startsWith("skirt_") || name.startsWith("tendril_");
    }

    /** Cycling rainbow, leaning toward purple at night and pink when she is enraged. */
    private static int rainbow(EmpressOfLight entity, float partialTick) {
        float cycle = (float) (ClientConfig.RAINBOW_SECONDS.get() * 20.0);
        float hue = ((entity.tickCount + partialTick) / cycle) % 1.0F;
        int rgb = Mth.hsvToRgb(hue, ClientConfig.RAINBOW_SATURATION.get().floatValue(), 1.0F);
        int lean = entity.isEnraged() ? DAY_TINT : NIGHT_TINT;
        float k = ClientConfig.FORM_TINT.get().floatValue();
        int r = Mth.lerpInt(k, FastColor.ARGB32.red(rgb), FastColor.ARGB32.red(lean));
        int g = Mth.lerpInt(k, FastColor.ARGB32.green(rgb), FastColor.ARGB32.green(lean));
        int b = Mth.lerpInt(k, FastColor.ARGB32.blue(rgb), FastColor.ARGB32.blue(lean));
        return r << 16 | g << 8 | b;
    }

    @Override
    public void renderCube(PoseStack poseStack, GeoCube cube, VertexConsumer buffer, int packedLight, int packedOverlay, int colour) {
        if (glowPass && !glowCubes.contains(cube)) {
            return;
        }
        super.renderCube(poseStack, cube, buffer, packedLight, packedOverlay, colour);
    }

    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f poseState, Vector3f normal, VertexConsumer buffer, int packedLight, int packedOverlay, int colour) {
        if (glowPass && !glowQuads.contains(quad)) {
            return;
        }
        super.createVerticesOfQuad(quad, poseState, normal, buffer, packedLight, packedOverlay, colour);
    }

    /** Reads the glowmask once per baked model. If it can't be read, the glow layer draws every face like before. */
    private void findGlowFaces(BakedGeoModel model) {
        if (model == glowModel) {
            return;
        }
        glowModel = model;
        glowCubes.clear();
        glowQuads.clear();
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(GLOWMASK); NativeImage image = NativeImage.read(in)) {
            for (GeoBone bone : model.topLevelBones()) {
                findGlowFaces(bone, image);
            }
            // Finding nothing means something went wrong reading it: better to draw everything than lose the glow.
            glowKnown = !glowQuads.isEmpty();
        } catch (IOException e) {
            glowKnown = false;
        }
    }

    private void findGlowFaces(GeoBone bone, NativeImage image) {
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad != null && glows(quad, image)) {
                    glowQuads.add(quad);
                    glowCubes.add(cube);
                }
            }
        }
        for (GeoBone child : bone.getChildBones()) {
            findGlowFaces(child, image);
        }
    }

    private static boolean glows(GeoQuad quad, NativeImage image) {
        float minU = 1, minV = 1, maxU = 0, maxV = 0;
        for (GeoVertex vertex : quad.vertices()) {
            minU = Math.min(minU, vertex.texU());
            maxU = Math.max(maxU, vertex.texU());
            minV = Math.min(minV, vertex.texV());
            maxV = Math.max(maxV, vertex.texV());
        }
        int x0 = Mth.clamp(Mth.floor(minU * image.getWidth()), 0, image.getWidth() - 1);
        int y0 = Mth.clamp(Mth.floor(minV * image.getHeight()), 0, image.getHeight() - 1);
        int x1 = Mth.clamp(Mth.ceil(maxU * image.getWidth()), x0 + 1, image.getWidth());
        int y1 = Mth.clamp(Mth.ceil(maxV * image.getHeight()), y0 + 1, image.getHeight());
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                if ((image.getPixelRGBA(x, y) >>> 24) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private void ghost(EmpressOfLight entity, BakedGeoModel model, RenderType type, PoseStack poseStack, MultiBufferSource buffers,
                       float partialTick, Vec3 offset, float hue, float alpha) {
        int[] c = Vfx.color(hue, 0.65F, 1.0F);
        int color = FastColor.ARGB32.color(Mth.clamp((int) (alpha * 255), 0, 255), c[0], c[1], c[2]);
        poseStack.pushPose();
        poseStack.translate(offset.x, offset.y, offset.z);
        reRender(model, poseStack, buffers, entity, type, buffers.getBuffer(type), partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        poseStack.popPose();
    }

    @Override
    protected void applyRotations(EmpressOfLight entity, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick, float nativeScale) {
        super.applyRotations(entity, poseStack, ageInTicks, rotationYaw, partialTick, nativeScale);
        if (entity.getVisual() == EmpressOfLight.VISUAL_WINDUP) {
            // Eased spin that starts and ends facing forward.
            float t = Mth.clamp((entity.tickCount + partialTick - entity.windupStart) / entity.windupTicks(), 0.0F, 1.0F);
            float eased = t * t * (3.0F - 2.0F * t);
            poseStack.mulPose(Axis.YP.rotationDegrees(eased * 360.0F * WINDUP_TURNS));
        }
    }
}

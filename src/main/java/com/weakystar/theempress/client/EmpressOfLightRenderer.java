package com.weakystar.theempress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.weakystar.theempress.TheEmpress;
import com.weakystar.theempress.entity.EmpressOfLight;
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
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class EmpressOfLightRenderer extends GeoEntityRenderer<EmpressOfLight> {
    private static final int ORBIT_GHOSTS = 5;
    private static final float WINDUP_TURNS = 2.0F;

    public EmpressOfLightRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, "empress_of_light"), "head_look"));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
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
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);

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
            float t = Mth.clamp((age - entity.windupStart) / EmpressOfLight.WINDUP_TICKS, 0.0F, 1.0F);
            float radius = 3.0F * (1.0F - t * 0.7F);
            for (int i = 0; i < ORBIT_GHOSTS; i++) {
                float angle = age * 0.35F + i * Mth.TWO_PI / ORBIT_GHOSTS;
                Vec3 offset = new Vec3(Mth.cos(angle) * radius, 0.0, Mth.sin(angle) * radius);
                ghost(entity, model, type, poseStack, buffers, partialTick, offset, (float) i / ORBIT_GHOSTS + age * 0.02F, 0.25F + 0.3F * t);
            }
        }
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
            float t = Mth.clamp((entity.tickCount + partialTick - entity.windupStart) / EmpressOfLight.WINDUP_TICKS, 0.0F, 1.0F);
            float eased = t * t * (3.0F - 2.0F * t);
            poseStack.mulPose(Axis.YP.rotationDegrees(eased * 360.0F * WINDUP_TURNS));
        }
    }
}

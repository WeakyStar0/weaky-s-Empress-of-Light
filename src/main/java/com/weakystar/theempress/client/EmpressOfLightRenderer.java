package com.weakystar.theempress.client;

import com.weakystar.theempress.TheEmpress;
import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class EmpressOfLightRenderer extends GeoEntityRenderer<EmpressOfLight> {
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
}

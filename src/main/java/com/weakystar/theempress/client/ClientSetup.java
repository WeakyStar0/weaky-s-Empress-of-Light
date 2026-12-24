package com.weakystar.theempress.client;

import com.weakystar.theempress.TheEmpress;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = TheEmpress.MODID, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TheEmpress.EMPRESS_OF_LIGHT.get(), EmpressOfLightRenderer::new);
        event.registerEntityRenderer(TheEmpress.PRISMATIC_BOLT.get(), PrismaticBoltRenderer::new);
        event.registerEntityRenderer(TheEmpress.SUN_DANCE.get(), SunDanceRenderer::new);
        event.registerEntityRenderer(TheEmpress.EVERLASTING_RAINBOW.get(), EverlastingRainbowRenderer::new);
        event.registerEntityRenderer(TheEmpress.ETHEREAL_LANCE.get(), EtherealLanceRenderer::new);
    }
}

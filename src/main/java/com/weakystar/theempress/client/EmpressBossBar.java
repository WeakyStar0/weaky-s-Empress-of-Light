package com.weakystar.theempress.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.weakystar.theempress.ClientConfig;
import com.weakystar.theempress.TheEmpress;
import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/** Her own boss bar: a frame that changes in phase 2 and a fill that drains from right to left. */
@EventBusSubscriber(modid = TheEmpress.MODID, value = Dist.CLIENT)
public final class EmpressBossBar {
    private static final ResourceLocation FRAME = texture("frame");
    private static final ResourceLocation FRAME_PHASE_TWO = texture("frame_phase2");
    private static final ResourceLocation FILL = texture("fill");
    private static final int WIDTH = 256;
    private static final int HEIGHT = 64;
    /** Where the fill strip sits inside the 256x64 texture. */
    private static final int FILL_X = 37;
    private static final int FILL_WIDTH = 182;
    /** Top and bottom of the painted frame inside the texture. */
    private static final int FRAME_TOP = 13;
    private static final int FRAME_BOTTOM = 52;

    private EmpressBossBar() {
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, "textures/gui/boss_bar/" + name + ".png");
    }

    /** Leaving a world doesn't remove its entities one by one, so drop them here or the old world stays in memory. */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        EmpressOfLight.CLIENT_BOSS_BARS.clear();
    }

    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!ClientConfig.CUSTOM_BOSS_BAR.get()) {
            return;
        }
        LerpingBossEvent bar = event.getBossEvent();
        EmpressOfLight empress = EmpressOfLight.CLIENT_BOSS_BARS.get(bar.getId());
        if (empress == null) {
            return;
        }
        if (empress.isRemoved() || empress.level() != Minecraft.getInstance().level) {
            EmpressOfLight.CLIENT_BOSS_BARS.remove(bar.getId());
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int x = (graphics.guiWidth() - WIDTH) / 2;
        int y = event.getY();

        RenderSystem.enableBlend();
        graphics.blit(empress.isPhaseTwo() ? FRAME_PHASE_TWO : FRAME, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
        int filled = Mth.ceil(FILL_WIDTH * Mth.clamp(bar.getProgress(), 0.0F, 1.0F));
        if (filled > 0) {
            graphics.blit(FILL, x + FILL_X, y, FILL_X, 0, filled, HEIGHT, WIDTH, HEIGHT);
        }
        RenderSystem.disableBlend();

        // Name above the frame, exact health under it.
        graphics.drawString(font, bar.getName(), (graphics.guiWidth() - font.width(bar.getName())) / 2, y + FRAME_TOP - font.lineHeight - 1, 0xFFFFFF);
        String health = String.format("%.0f / %.0f", Math.max(empress.getHealth(), 0.0F), empress.getMaxHealth());
        graphics.drawString(font, health, (graphics.guiWidth() - font.width(health)) / 2, y + FRAME_BOTTOM + 2, 0xFFFFFF);

        event.setIncrement(FRAME_BOTTOM + 2 + font.lineHeight + 3);
        event.setCanceled(true);
    }
}

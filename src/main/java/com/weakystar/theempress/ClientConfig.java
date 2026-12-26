package com.weakystar.theempress;

import net.neoforged.neoforge.common.ModConfigSpec;

public class ClientConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue RAINBOW_SECONDS;
    public static final ModConfigSpec.DoubleValue RAINBOW_SATURATION;
    public static final ModConfigSpec.DoubleValue FORM_TINT;
    public static final ModConfigSpec.BooleanValue CUSTOM_BOSS_BAR;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Phase 2: her hair, skirt and tendrils cycle through the rainbow.").push("rainbow");
        RAINBOW_SECONDS = b.comment("Seconds for one full cycle through the colors.")
                .defineInRange("cycleSeconds", 4.0, 0.5, 60.0);
        RAINBOW_SATURATION = b.comment("How strong the rainbow colors are. 0 is white.")
                .defineInRange("saturation", 0.75, 0.0, 1.0);
        FORM_TINT = b.comment("How far the rainbow leans toward purple at night and pink when she is enraged in daytime. 0 is pure rainbow.")
                .defineInRange("formTint", 0.5, 0.0, 1.0);
        b.pop();

        CUSTOM_BOSS_BAR = b.comment("Draw her own boss bar instead of the vanilla one.")
                .define("customBossBar", true);

        SPEC = b.build();
    }
}

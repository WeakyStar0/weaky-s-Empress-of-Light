package com.weakystar.theempress;

import com.weakystar.theempress.entity.Tier;
import net.minecraft.world.Difficulty;
import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.EnumValue<Tier> EASY_TIER;
    public static final ModConfigSpec.EnumValue<Tier> NORMAL_TIER;
    public static final ModConfigSpec.EnumValue<Tier> HARD_TIER;

    public static final TierValues CLASSIC;
    public static final TierValues EXPERT;
    public static final TierValues MASTER;

    public static final ModConfigSpec.DoubleValue PHASE1_ARMOR;
    public static final ModConfigSpec.DoubleValue PHASE1_TOUGHNESS;
    public static final ModConfigSpec.DoubleValue PHASE2_ARMOR;
    public static final ModConfigSpec.DoubleValue PHASE2_TOUGHNESS;

    public static final ModConfigSpec.DoubleValue LEAVE_DISTANCE;
    public static final ModConfigSpec.DoubleValue LEAVE_SECONDS;
    public static final ModConfigSpec.BooleanValue BOLTS_THROUGH_WALLS;

    public static final ModConfigSpec.DoubleValue HITBOX_SCALE;
    public static final ModConfigSpec.DoubleValue TELEGRAPH_SCALE;
    public static final ModConfigSpec.DoubleValue COUNT_SCALE;
    public static final ModConfigSpec.DoubleValue SPEED_SCALE;

    public static final ModConfigSpec.BooleanValue LEASH;
    public static final ModConfigSpec.DoubleValue LEASH_RADIUS;

    public static final ModConfigSpec.EnumValue<Enrage> ENRAGE;
    public static final ModConfigSpec.BooleanValue ENRAGE_ONE_SHOT;

    public static final ModConfigSpec.BooleanValue TERRAPRISMA_ALWAYS;
    public static final ModConfigSpec.BooleanValue FAE_FLAYER;

    public enum Enrage { DAYTIME, ALWAYS, NEVER }

    public record PhaseDamage(ModConfigSpec.DoubleValue contact, ModConfigSpec.DoubleValue dash,
                              ModConfigSpec.DoubleValue prismaticBolt, ModConfigSpec.DoubleValue sunDance,
                              ModConfigSpec.DoubleValue everlastingRainbow, ModConfigSpec.DoubleValue etherealLance) {
    }

    public record TierValues(ModConfigSpec.DoubleValue health, PhaseDamage phase1, PhaseDamage phase2) {
    }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Which set of numbers and attacks she uses on each world difficulty.",
                "CLASSIC, EXPERT or MASTER. EXPERT and MASTER fire more projectiles; MASTER only has more health and damage.",
                "On Peaceful she can't exist, like every hostile mob.").push("difficulty");
        EASY_TIER = b.defineEnum("easy", Tier.CLASSIC);
        NORMAL_TIER = b.defineEnum("normal", Tier.CLASSIC);
        HARD_TIER = b.defineEnum("hard", Tier.MASTER);
        b.pop();

        b.comment("Numbers come from the Terraria wiki, converted the same way Confluence converts its bosses",
                "(health x0.39, damage x0.48). Phase 2 starts below half health.").push("classic");
        CLASSIC = tier(b, 27300.0,
                new double[]{38, 58, 43, 48, 43, 48},
                new double[]{38, 58, 48, 58, 48, 58});
        b.pop();
        b.push("expert");
        EXPERT = tier(b, 38220.0,
                new double[]{53, 79, 58, 67, 58, 58},
                new double[]{53, 79, 67, 77, 67, 67});
        b.pop();
        b.push("master");
        MASTER = tier(b, 48730.0,
                new double[]{119, 179, 86, 101, 86, 86},
                new double[]{119, 179, 101, 115, 101, 101});
        b.pop();

        b.push("armor");
        PHASE1_ARMOR = b.defineInRange("phase1Armor", 17.0, 0.0, 1024.0);
        PHASE1_TOUGHNESS = b.defineInRange("phase1Toughness", 7.0, 0.0, 1024.0);
        PHASE2_ARMOR = b.defineInRange("phase2Armor", 22.0, 0.0, 1024.0);
        PHASE2_TOUGHNESS = b.defineInRange("phase2Toughness", 9.0, 0.0, 1024.0);
        b.pop();

        b.push("behavior");
        LEAVE_DISTANCE = b.comment("She leaves when no player is this close (blocks)...")
                .defineInRange("leaveDistance", 96.0, 16.0, 512.0);
        LEAVE_SECONDS = b.comment("...for this long, or when every player is dead.")
                .defineInRange("leaveSeconds", 10.0, 0.0, 600.0);
        BOLTS_THROUGH_WALLS = b.comment("Prismatic Bolts fly through blocks, like in Terraria. When false they disappear on hitting a block.")
                .define("boltsThroughWalls", true);
        b.pop();

        b.comment("Knobs for making the fight easier or harder. 1.0 = default.").push("tuning");
        HITBOX_SCALE = b.comment("Size of her projectiles. Their drawn size and hit size always change together.")
                .defineInRange("hitboxScale", 1.0, 0.25, 4.0);
        TELEGRAPH_SCALE = b.comment("How long lance warning lines show before the lances fly. Lower = less time to react.")
                .defineInRange("telegraphScale", 1.0, 0.25, 4.0);
        COUNT_SCALE = b.comment("How many projectiles she fires per attack.")
                .defineInRange("countScale", 1.0, 0.25, 4.0);
        SPEED_SCALE = b.comment("How fast her projectiles and her dash move.")
                .defineInRange("speedScale", 1.0, 0.5, 3.0);
        b.pop();

        b.comment("Players fighting her who fly too far away get lance walls in front of them, aimed back at them.",
                "Nobody is trapped: you can still push through and escape.").push("leash");
        LEASH = b.define("enabled", true);
        LEASH_RADIUS = b.comment("Distance from her (blocks) where the lance walls start.")
                .defineInRange("radius", 32.0, 8.0, 256.0);
        b.pop();

        b.comment("Enraged she deals true damage (ignores armor, Protection and Resistance) and her attacks turn yellow.",
                "DAYTIME: enraged while it is day, calm again at night, like in Terraria. ALWAYS or NEVER ignore the time.").push("enrage");
        ENRAGE = b.defineEnum("mode", Enrage.DAYTIME);
        ENRAGE_ONE_SHOT = b.comment("Enraged attacks deal Terraria's daytime damage (9999 contact and dash, 19998 projectiles), killing in one hit.")
                .define("oneShot", false);
        b.pop();

        b.comment("Only used when Confluence is installed.").push("confluence");
        TERRAPRISMA_ALWAYS = b.comment("Terraprisma drops on every kill. When false it only drops if all of her damage was taken in daytime.")
                .define("terraprismaAlwaysDrops", false);
        FAE_FLAYER = b.comment("Give Confluence's Fae Flayer achievement to nearby players when she dies.")
                .define("faeFlayerAchievement", true);
        b.pop();

        SPEC = b.build();
    }

    private static TierValues tier(ModConfigSpec.Builder b, double health, double[] p1, double[] p2) {
        ModConfigSpec.DoubleValue hp = b.defineInRange("health", health, 1.0, 1_000_000.0);
        b.push("phase1");
        PhaseDamage d1 = damage(b, p1);
        b.pop();
        b.push("phase2");
        PhaseDamage d2 = damage(b, p2);
        b.pop();
        return new TierValues(hp, d1, d2);
    }

    private static PhaseDamage damage(ModConfigSpec.Builder b, double[] v) {
        return new PhaseDamage(
                b.comment("Touching her.").defineInRange("contact", v[0], 0.0, 100_000.0),
                b.defineInRange("dash", v[1], 0.0, 100_000.0),
                b.defineInRange("prismaticBolt", v[2], 0.0, 100_000.0),
                b.defineInRange("sunDance", v[3], 0.0, 100_000.0),
                b.defineInRange("everlastingRainbow", v[4], 0.0, 100_000.0),
                b.defineInRange("etherealLance", v[5], 0.0, 100_000.0));
    }

    public static Tier tierFor(Difficulty difficulty) {
        return switch (difficulty) {
            case EASY -> EASY_TIER.get();
            case HARD -> HARD_TIER.get();
            default -> NORMAL_TIER.get();
        };
    }

    public static TierValues values(Tier tier) {
        return switch (tier) {
            case CLASSIC -> CLASSIC;
            case EXPERT -> EXPERT;
            case MASTER -> MASTER;
        };
    }
}

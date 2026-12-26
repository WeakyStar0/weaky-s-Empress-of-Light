package com.weakystar.theempress.entity;

import com.weakystar.theempress.TheEmpress;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public final class EmpressDamage {
    public static final ResourceKey<DamageType> CONTACT = key("contact");
    public static final ResourceKey<DamageType> DASH = key("dash");
    public static final ResourceKey<DamageType> PRISMATIC_BOLT = key("prismatic_bolt");
    public static final ResourceKey<DamageType> SUN_DANCE = key("sun_dance");
    public static final ResourceKey<DamageType> EVERLASTING_RAINBOW = key("everlasting_rainbow");
    public static final ResourceKey<DamageType> ETHEREAL_LANCE = key("ethereal_lance");
    /** Daytime versions: same death messages, but they ignore armor, Protection and Resistance. */
    private static final Map<ResourceKey<DamageType>, ResourceKey<DamageType>> ENRAGED = Map.of(
            CONTACT, key("enraged_contact"),
            DASH, key("enraged_dash"),
            PRISMATIC_BOLT, key("enraged_prismatic_bolt"),
            SUN_DANCE, key("enraged_sun_dance"),
            EVERLASTING_RAINBOW, key("enraged_everlasting_rainbow"),
            ETHEREAL_LANCE, key("enraged_ethereal_lance"));

    private EmpressDamage() {
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, name));
    }

    public static ResourceKey<DamageType> enraged(ResourceKey<DamageType> type) {
        return ENRAGED.getOrDefault(type, type);
    }

    public static DamageSource source(Level level, ResourceKey<DamageType> type, @Nullable Entity direct, @Nullable Entity causing) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), direct, causing);
    }
}

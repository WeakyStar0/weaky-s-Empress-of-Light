package com.weakystar.theempress;

import com.weakystar.theempress.entity.EmpressOfLight;
import com.weakystar.theempress.entity.projectile.EtherealLance;
import com.weakystar.theempress.entity.projectile.EverlastingRainbow;
import com.weakystar.theempress.entity.projectile.PrismaticBolt;
import com.weakystar.theempress.entity.projectile.SunDanceBeam;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

@Mod(TheEmpress.MODID)
public class TheEmpress {
    public static final String MODID = "the_empress";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** Her health goes far above vanilla's 1024 cap, so the cap is raised to this. */
    private static final double MAX_HEALTH_CAP = 1_000_000.0;

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(Registries.SOUND_EVENT, MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<EmpressOfLight>> EMPRESS_OF_LIGHT = ENTITY_TYPES.register("empress_of_light",
            () -> EntityType.Builder.of(EmpressOfLight::new, MobCategory.MONSTER)
                    .sized(1.5F, 5.4F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build("empress_of_light"));

    public static final DeferredHolder<EntityType<?>, EntityType<PrismaticBolt>> PRISMATIC_BOLT = projectile("prismatic_bolt", PrismaticBolt::new, 0.5F);
    public static final DeferredHolder<EntityType<?>, EntityType<SunDanceBeam>> SUN_DANCE = projectile("sun_dance", SunDanceBeam::new, 1.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<EverlastingRainbow>> EVERLASTING_RAINBOW = projectile("everlasting_rainbow", EverlastingRainbow::new, 1.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<EtherealLance>> ETHEREAL_LANCE = projectile("ethereal_lance", EtherealLance::new, 0.5F);

    // Custom texture instead of the two-color egg: white tint keeps it as drawn.
    public static final DeferredItem<DeferredSpawnEggItem> EMPRESS_OF_LIGHT_SPAWN_EGG = ITEMS.register("empress_of_light_spawn_egg",
            () -> new DeferredSpawnEggItem(EMPRESS_OF_LIGHT, 0xFFFFFF, 0xFFFFFF, new Item.Properties()));

    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SPAWN = sound("entity.empress_of_light.spawn");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DEATH = sound("entity.empress_of_light.death");
    /** Fixed range so it carries as far as her other sounds while staying quiet (volume is set in sounds.json). */
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_HURT = SOUND_EVENTS.register("entity.empress_of_light.hurt",
            () -> SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "entity.empress_of_light.hurt"), 64.0F));
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_BOLT = sound("entity.empress_of_light.prismatic_bolt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_BOLT_2 = sound("entity.empress_of_light.prismatic_bolt_2");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SUN_DANCE = sound("entity.empress_of_light.sun_dance");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_RAINBOW = sound("entity.empress_of_light.everlasting_rainbow");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_LANCE = sound("entity.empress_of_light.ethereal_lance");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DASH = sound("entity.empress_of_light.dash");

    public TheEmpress(IEventBus modBus, ModContainer container) {
        ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        SOUND_EVENTS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modBus.addListener(this::registerAttributes);
        modBus.addListener(this::addToCreativeTabs);
        modBus.addListener(this::commonSetup);
    }

    private static <T extends net.minecraft.world.entity.Entity> DeferredHolder<EntityType<?>, EntityType<T>> projectile(
            String name, EntityType.EntityFactory<T> factory, float size) {
        return ENTITY_TYPES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MISC)
                .sized(size, size)
                .fireImmune()
                .noSave()
                .noSummon()
                .clientTrackingRange(10)
                .updateInterval(1)
                .build(name));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, name)));
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(EMPRESS_OF_LIGHT.get(), EmpressOfLight.createAttributes().build());
    }

    private void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(EMPRESS_OF_LIGHT_SPAWN_EGG);
        }
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        // Same fix as Confluence and AttributeFix; never lowers a cap another mod already raised.
        event.enqueueWork(() -> {
            if (Attributes.MAX_HEALTH.value() instanceof RangedAttribute health && health.getMaxValue() < MAX_HEALTH_CAP) {
                health.maxValue = MAX_HEALTH_CAP;
            }
        });
    }
}

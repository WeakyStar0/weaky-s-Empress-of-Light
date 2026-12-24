package com.weakystar.theempress;

import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(TheEmpress.MODID)
public class TheEmpress {
    public static final String MODID = "the_empress";

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<EmpressOfLight>> EMPRESS_OF_LIGHT = ENTITY_TYPES.register("empress_of_light",
            () -> EntityType.Builder.of(EmpressOfLight::new, MobCategory.MONSTER)
                    .sized(1.5F, 5.4F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build("empress_of_light"));

    // Custom texture instead of the two-color egg: white tint keeps it as drawn.
    public static final DeferredItem<DeferredSpawnEggItem> EMPRESS_OF_LIGHT_SPAWN_EGG = ITEMS.register("empress_of_light_spawn_egg",
            () -> new DeferredSpawnEggItem(EMPRESS_OF_LIGHT, 0xFFFFFF, 0xFFFFFF, new Item.Properties()));

    public TheEmpress(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(this::registerAttributes);
        modBus.addListener(this::addToCreativeTabs);
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(EMPRESS_OF_LIGHT.get(), EmpressOfLight.createAttributes().build());
    }

    private void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(EMPRESS_OF_LIGHT_SPAWN_EGG);
        }
    }
}

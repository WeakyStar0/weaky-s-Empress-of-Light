package com.weakystar.theempress.entity;

import com.weakystar.theempress.TheEmpress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Killing Confluence's Prismatic Lacewing summons her where it died. Only one Empress can exist at a time, however
 * she is spawned (Lacewing, spawn egg, command).
 * The check looks at the Empresses that actually exist in every loaded dimension instead of keeping a flag. She is
 * never saved to disk, so once she is gone she is really gone and nothing can be left blocking the next fight.
 */
@EventBusSubscriber(modid = TheEmpress.MODID)
public final class EmpressSummoning {
    private static final ResourceLocation LACEWING = ResourceLocation.fromNamespaceAndPath("confluence", "prismatic_lacewing");

    private EmpressSummoning() {
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof Player)) {
            return;
        }
        if (!LACEWING.equals(BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType())) || level.getDifficulty() == Difficulty.PEACEFUL) {
            return;
        }
        if (exists(level.getServer(), null)) {
            return;
        }
        EmpressOfLight empress = TheEmpress.EMPRESS_OF_LIGHT.get().create(level);
        if (empress == null) {
            return;
        }
        empress.moveTo(dead.getX(), dead.getY(), dead.getZ(), level.random.nextFloat() * 360.0F, 0.0F);
        empress.finalizeSpawn(level, level.getCurrentDifficultyAt(empress.blockPosition()), MobSpawnType.EVENT, null);
        level.addFreshEntity(empress);
    }

    /** Stops the spawn egg before it is used, so it isn't used up for nothing, and says why. */
    @SubscribeEvent
    public static void onEggOnBlock(PlayerInteractEvent.RightClickBlock event) {
        if (blockEgg(event)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onEggInAir(PlayerInteractEvent.RightClickItem event) {
        if (blockEgg(event)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    private static boolean blockEgg(PlayerInteractEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.getItemStack().is(TheEmpress.EMPRESS_OF_LIGHT_SPAWN_EGG.get())
                || !exists(level.getServer(), null)) {
            return false;
        }
        event.getEntity().displayClientMessage(Component.translatable("message.the_empress.already_here"), true);
        return true;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof EmpressOfLight joining && event.getLevel() instanceof ServerLevel level
                && exists(level.getServer(), joining)) {
            event.setCanceled(true);
        }
    }

    /** True if an Empress other than {@code except} is in any loaded dimension, including one playing her death animation. */
    public static boolean exists(MinecraftServer server, @Nullable Entity except) {
        for (ServerLevel level : server.getAllLevels()) {
            if (!level.getEntities(TheEmpress.EMPRESS_OF_LIGHT.get(), empress -> empress != except && !empress.isRemoved()).isEmpty()) {
                return true;
            }
        }
        return false;
    }
}

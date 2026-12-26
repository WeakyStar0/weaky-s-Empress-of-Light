package com.weakystar.theempress.devtest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.logging.LogUtils;
import com.weakystar.theempress.TheEmpress;
import com.weakystar.theempress.entity.EmpressOfLight;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/** Dev server only: a fake survival player for the automated fight test (run/world/datapacks/empress_test). */
@EventBusSubscriber(modid = TheEmpress.MODID)
public final class DevTest {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<ServerPlayer> MOCKS = new ArrayList<>();
    private static final TreeSet<String> ATTACKS = new TreeSet<>();
    private static final TreeSet<String> MODES = new TreeSet<>();
    private static final TreeSet<String> VISUALS = new TreeSet<>();
    private static final Map<String, Integer> SPAWNED = new TreeMap<>();
    private static final Map<String, String> HURT = new TreeMap<>();
    private static final List<String> SEQUENCE = new ArrayList<>();
    private static String lastAttack = "";
    private static int ticks;
    private static String motion = "circle";
    private static int leashLances;
    private static double minDy = 1.0E9;
    private static double maxDy = -1.0E9;
    private static double maxDist;

    private DevTest() {
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("etest")
                .then(Commands.literal("spawn").executes(c -> {
                    spawn(c.getSource().getLevel());
                    return 1;
                }))
                .then(Commands.argument("motion", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                    motion = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "motion");
                    LOGGER.info("ETEST motion {}", motion);
                    return 1;
                }))
                .then(Commands.literal("report").executes(c -> {
                    report(c.getSource().getLevel());
                    return 1;
                }))
                .then(Commands.literal("remove").executes(c -> {
                    for (ServerPlayer p : MOCKS) {
                        c.getSource().getServer().getPlayerList().remove(p);
                    }
                    MOCKS.clear();
                    LOGGER.info("ETEST mocks removed");
                    return 1;
                })));
    }

    private static void spawn(ServerLevel level) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "Target"), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100000.0);
        player.setHealth(player.getMaxHealth());
        player.teleportTo(level, 6.0, 0.0, 0.0, 0.0F, 0.0F);
        level.getChunkSource().move(player);
        MOCKS.add(player);
        LOGGER.info("ETEST mock spawned, max health {}", player.getMaxHealth());
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        ticks++;
        for (ServerPlayer p : MOCKS) {
            if (!p.isAlive()) {
                continue;
            }
            if (motion.equals("circle")) {
                // Runs in a circle so the "moving target" paths get used.
                double a = ticks * 0.03;
                p.teleportTo(p.serverLevel(), Math.cos(a) * 6.0, 0.0, Math.sin(a) * 6.0, 0.0F, 0.0F);
            } else if (motion.equals("fast")) {
                // About 1 block per tick, like fast flight gear.
                double a = ticks * 0.05;
                p.teleportTo(p.serverLevel(), Math.cos(a) * 20.0, 5.0 + Math.sin(a * 0.5) * 4.0, Math.sin(a) * 20.0, 0.0F, 0.0F);
            } else if (motion.equals("far")) {
                // Stays 45 blocks from her, slowly circling.
                List<? extends EmpressOfLight> list = p.serverLevel().getEntities(EntityTypeTest.forClass(EmpressOfLight.class), e -> e.isAlive());
                if (!list.isEmpty()) {
                    EmpressOfLight e = list.get(0);
                    double a = ticks * 0.01;
                    p.teleportTo(p.serverLevel(), e.getX() + Math.cos(a) * 45.0, e.getY(), e.getZ() + Math.sin(a) * 45.0, 0.0F, 0.0F);
                }
            }
            p.doTick();
            p.serverLevel().getChunkSource().move(p);
            p.setHealth(p.getMaxHealth());
        }
        if (MOCKS.isEmpty()) {
            return;
        }
        for (EmpressOfLight e : MOCKS.get(0).serverLevel().getEntities(EntityTypeTest.forClass(EmpressOfLight.class), e -> e.isAlive())) {
            ServerPlayer t = MOCKS.get(0);
            if (t.isAlive()) {
                double dy = e.getY() - t.getY();
                minDy = Math.min(minDy, dy);
                maxDy = Math.max(maxDy, dy);
                maxDist = Math.max(maxDist, e.distanceTo(t));
            }
            String mode = String.valueOf(field(e, "mode"));
            String attack = String.valueOf(field(e, "attack"));
            MODES.add(mode);
            if (Boolean.TRUE.equals(field(e, "secondDash")) && e.getVisual() == EmpressOfLight.VISUAL_DASH) {
                MODES.add("SECOND_DASH");
            }
            VISUALS.add(String.valueOf(e.getVisual()));
            if ("ATTACK".equals(mode)) {
                String key = (e.isPhaseTwo() ? "P2:" : "P1:") + attack;
                ATTACKS.add(key);
                if (!key.equals(lastAttack)) {
                    SEQUENCE.add(key);
                    lastAttack = key;
                }
            } else if (!"WAIT".equals(mode)) {
                lastAttack = "";
            }
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).toString();
        if (id.startsWith(TheEmpress.MODID)) {
            SPAWNED.merge(id, 1, Integer::sum);
        }
        if (event.getEntity() instanceof com.weakystar.theempress.entity.projectile.EtherealLance lance && lance.getTelegraph() == 12) {
            leashLances++;
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && MOCKS.contains(p)) {
            HURT.putIfAbsent(event.getSource().typeHolder().getRegisteredName(), String.format("%.1f", event.getAmount()));
        }
    }

    private static Object field(Object o, String name) {
        try {
            Field f = EmpressOfLight.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException ex) {
            return "?";
        }
    }

    private static void report(ServerLevel level) {
        LOGGER.info("ETEST attacks {}", ATTACKS);
        LOGGER.info("ETEST sequence {}", SEQUENCE);
        LOGGER.info("ETEST modes {} visuals {}", MODES, VISUALS);
        LOGGER.info("ETEST spawned {}", SPAWNED);
        LOGGER.info("ETEST hurt {}", HURT);
        LOGGER.info("ETEST leash lances {}", leashLances);
        leashLances = 0;
        LOGGER.info(String.format("ETEST height vs target min %.1f max %.1f, farthest %.1f", minDy, maxDy, maxDist));
        minDy = 1.0E9;
        maxDy = -1.0E9;
        maxDist = 0.0;
        for (EmpressOfLight e : level.getEntities(EntityTypeTest.forClass(EmpressOfLight.class), e -> true)) {
            LOGGER.info("ETEST empress health {}/{} armor {} toughness {} phase2 {} pos {}", e.getHealth(), e.getMaxHealth(),
                    e.getAttributeValue(Attributes.ARMOR), e.getAttributeValue(Attributes.ARMOR_TOUGHNESS), e.isPhaseTwo(), e.position());
        }
        SEQUENCE.clear();
    }
}

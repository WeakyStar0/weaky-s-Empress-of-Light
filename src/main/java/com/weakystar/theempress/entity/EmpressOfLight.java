package com.weakystar.theempress.entity;

import com.weakystar.theempress.Config;
import com.weakystar.theempress.TheEmpress;
import com.weakystar.theempress.entity.projectile.EtherealLance;
import com.weakystar.theempress.entity.projectile.EverlastingRainbow;
import com.weakystar.theempress.entity.projectile.PrismaticBolt;
import com.weakystar.theempress.entity.projectile.SunDanceBeam;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The Empress of Light. Follows the Terraria attack pattern: a fixed attack cycle, and a faster
 * second cycle once she drops below half health.
 */
public class EmpressOfLight extends Monster implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.empress_of_light.idle");
    private static final RawAnimation BATTLE = RawAnimation.begin().thenLoop("animation.empress_of_light.battle");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.empress_of_light.death");
    private static final RawAnimation DASH_WINDUP = RawAnimation.begin().thenPlayAndHold("animation.empress_of_light.dash_windup");
    private static final RawAnimation TENDRILS = RawAnimation.begin().thenLoop("animation.empress_of_light.tendrils");

    private static final EntityDataAccessor<Boolean> FIGHTING = SynchedEntityData.defineId(EmpressOfLight.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> VISUAL = SynchedEntityData.defineId(EmpressOfLight.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> PHASE_TWO = SynchedEntityData.defineId(EmpressOfLight.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ENRAGED = SynchedEntityData.defineId(EmpressOfLight.class, EntityDataSerializers.BOOLEAN);
    /** Id of her server boss bar, so the client can tell which bar on screen is hers. */
    private static final EntityDataAccessor<Optional<UUID>> BOSS_BAR = SynchedEntityData.defineId(EmpressOfLight.class, EntityDataSerializers.OPTIONAL_UUID);
    /** Client only: Empresses by boss bar id, for drawing her custom bar. */
    public static final Map<UUID, EmpressOfLight> CLIENT_BOSS_BARS = new HashMap<>();

    public static final byte VISUAL_NONE = 0;
    public static final byte VISUAL_WINDUP = 1;
    public static final byte VISUAL_DASH = 2;

    /** Length of the dash wind-up, also used by the renderer for the spin. */
    public static final int WINDUP_TICKS = 20;
    /** How long a dash afterimage stays. */
    public static final int GHOST_TICKS = 12;
    // Length of the death animation (1.6 s).
    private static final int DEATH_TICKS = 32;
    private static final int SPAWN_TICKS = 60;
    private static final int TRANSITION_TICKS = 60;
    private static final int LEAVE_TICKS = 40;
    private static final double HOVER_HEIGHT = 7.0;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** Hitting her keeps you a "fighter" (leash applies) for this long. */
    private static final int FIGHTER_TICKS = 600;
    /** Grace time outside the leash before the first lance wall. */
    private static final int LEASH_FIRST_VOLLEY = 20;
    private static final int LEASH_TELEGRAPH = 12;
    /** How far from the target lance attacks start. */
    private static final double LANCE_DISTANCE = 11.0;
    private static final double WALL_SPACING = 2.2;
    /** Beams, spirals and touching her hurt a player at most this often, whatever the hurt call reports. */
    private static final int REPEAT_HIT_TICKS = 10;
    /** How far she can reappear ahead of a fast flyer after the phase change. */
    private static final double REAPPEAR_MAX_LEAD = 12.0;
    public static final int SECOND_WINDUP_TICKS = 10;

    private static final ResourceLocation FAE_FLAYER = ResourceLocation.fromNamespaceAndPath("confluence", "achievements/fae_flayer");
    private static final ResourceKey<LootTable> CONFLUENCE_LOOT = lootKey("compat/confluence/empress_of_light");
    private static final ResourceKey<LootTable> CONFLUENCE_DAYTIME_LOOT = lootKey("compat/confluence/empress_of_light_daytime");

    /** What hit you, for picking the damage number. */
    public enum Hit { CONTACT, DASH, PRISMATIC_BOLT, SUN_DANCE, EVERLASTING_RAINBOW, ETHEREAL_LANCE }

    private enum Mode { SPAWNING, INTERVAL, ATTACK, WAIT, TRANSITION, LEAVING }

    private enum Attack { BOLTS_1, BOLTS_2, DASH, SUN_DANCE, RAINBOW, LANCE_1, LANCE_2, LANCE_3 }

    private static final Attack[] PHASE_ONE_CYCLE = {
            Attack.BOLTS_1, Attack.DASH, Attack.SUN_DANCE, Attack.DASH, Attack.RAINBOW,
            Attack.BOLTS_1, Attack.DASH, Attack.LANCE_1, Attack.DASH, Attack.RAINBOW};
    private static final Attack[] PHASE_TWO_CYCLE = {
            Attack.LANCE_2, Attack.BOLTS_1, Attack.DASH, Attack.LANCE_3, Attack.RAINBOW,
            Attack.BOLTS_1, Attack.SUN_DANCE, Attack.LANCE_1, Attack.DASH, Attack.BOLTS_2};

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.PROGRESS);

    // Server state
    private Mode mode = Mode.SPAWNING;
    private int modeTicks;
    private int waitTicks;
    private int patternIndex;
    private Attack attack = Attack.BOLTS_1;
    private int stage;
    private int stageTicks;
    private Tier attackTier = Tier.CLASSIC;
    private boolean statsApplied;
    private boolean nightDamage;
    private int noTargetTicks;
    @Nullable
    private Player target;
    @Nullable
    private Vec3 lastTargetPos;
    private Vec3 targetVelocity = Vec3.ZERO;

    // Per-attack scratch
    private Vec3 anchor = Vec3.ZERO;
    private Vec3 dashDirection = Vec3.ZERO;
    private Vec3 dashAim = Vec3.ZERO;
    private double dashSpeed = 1.5;
    private boolean secondDash;
    private Vec3 frameForward = new Vec3(1, 0, 0);
    private Vec3 frameSide = new Vec3(0, 0, 1);
    private Vec3 lanceMove = Vec3.ZERO;
    private boolean lanceFromAbove;
    private float baseAngle;
    private double side = 1.0;

    /** Players who hit her, by the tick they last did. */
    private final Map<UUID, Integer> lastHitBy = new HashMap<>();
    private final Map<UUID, LeashState> leashed = new HashMap<>();
    /** Every player who hit her this fight, for the Fae Flayer achievement. */
    private final Set<UUID> attackers = new HashSet<>();
    /** Tick each player was last hurt by a repeating hit (beams, spirals, contact). */
    private final Map<UUID, Integer> lastRepeatHit = new HashMap<>();
    /** Players her attacks can hit, built once per game tick and shared by all her projectiles. */
    private List<ServerPlayer> hittable = List.of();
    private long hittableTick = Long.MIN_VALUE;

    private static final class LeashState {
        int outside;
        int nextVolley = LEASH_FIRST_VOLLEY;
        @Nullable
        Vec3 lastPos;
        Vec3 velocity = Vec3.ZERO;
    }

    /** Client only: where she was during a dash, for the rainbow afterimages. */
    public final Deque<Ghost> ghosts = new ArrayDeque<>();
    /** Client only: tick the current dash wind-up started on. */
    public int windupStart;
    /** Client only: the current wind-up is the quick second dash of phase 2. */
    private boolean windupFast;
    private byte lastVisual = VISUAL_NONE;

    public record Ghost(Vec3 pos, float bodyYaw, int tick) {
    }

    public EmpressOfLight(EntityType<? extends EmpressOfLight> type, Level level) {
        super(type, level);
        noPhysics = true;
        xpReward = 100;
        if (!level.isClientSide()) {
            entityData.set(BOSS_BAR, Optional.of(bossEvent.getId()));
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0)
                .add(Attributes.FOLLOW_RANGE, 128.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.ARMOR, 17.0)
                .add(Attributes.ARMOR_TOUGHNESS, 7.0);
    }

    private static ResourceKey<LootTable> lootKey(String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(TheEmpress.MODID, path));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FIGHTING, false);
        builder.define(VISUAL, VISUAL_NONE);
        builder.define(PHASE_TWO, false);
        builder.define(ENRAGED, false);
        builder.define(BOSS_BAR, Optional.empty());
    }

    // ---------------------------------------------------------------- basics

    @Override
    protected void registerGoals() {
        // Everything is driven by the attack cycle in customServerAiStep.
    }

    /** Always floats. Overridden instead of setNoGravity, which entity NBT resets. */
    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /** Never stored with the chunk: if everyone leaves or the world closes, the fight is over, like in Terraria. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Nullable
    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return TheEmpress.SOUND_HURT.get();
    }

    // Normal volume and pitch: the default would use her loud 4.0 volume and a random pitch.
    @Override
    protected void playHurtSound(DamageSource source) {
        playSound(getHurtSound(source), 1.0F, 1.0F);
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return TheEmpress.SOUND_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 4.0F;
    }

    public Vec3 center() {
        return position().add(0, getBbHeight() * 0.5, 0);
    }

    public byte getVisual() {
        return entityData.get(VISUAL);
    }

    public boolean isFighting() {
        return entityData.get(FIGHTING);
    }

    public boolean isPhaseTwo() {
        return entityData.get(PHASE_TWO);
    }

    private void setVisual(byte visual) {
        entityData.set(VISUAL, visual);
    }

    public static boolean isValidTarget(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    private static Vec3 chest(Entity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.55, 0);
    }

    // ---------------------------------------------------------------- damage

    public Tier currentTier() {
        return Config.tierFor(level().getDifficulty());
    }

    /** On the client this is what the server last sent, so the look always matches her damage. */
    public boolean isEnraged() {
        if (level().isClientSide()) {
            return entityData.get(ENRAGED);
        }
        return switch (Config.ENRAGE.get()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case DAYTIME -> level().isDay();
        };
    }

    public float attackDamage(Hit hit) {
        if (isEnraged() && Config.ENRAGE_ONE_SHOT.get()) {
            return hit == Hit.CONTACT || hit == Hit.DASH ? 9999.0F : 19998.0F;
        }
        Config.TierValues values = Config.values(currentTier());
        Config.PhaseDamage d = isPhaseTwo() ? values.phase2() : values.phase1();
        double damage = switch (hit) {
            case CONTACT -> d.contact().get();
            case DASH -> d.dash().get();
            case PRISMATIC_BOLT -> d.prismaticBolt().get();
            case SUN_DANCE -> d.sunDance().get();
            case EVERLASTING_RAINBOW -> d.everlastingRainbow().get();
            case ETHEREAL_LANCE -> d.etherealLance().get();
        };
        return (float) damage;
    }

    public DamageSource damage(ResourceKey<DamageType> type, Entity direct) {
        return EmpressDamage.source(level(), isEnraged() ? EmpressDamage.enraged(type) : type, direct, this);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.DROWN)) {
            return true;
        }
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && (mode == Mode.TRANSITION || mode == Mode.LEAVING || getVisual() == VISUAL_WINDUP)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide()) {
            if (!level().isDay()) {
                nightDamage = true;
            }
            if (source.getEntity() instanceof Player player) {
                lastHitBy.put(player.getUUID(), tickCount);
                attackers.add(player.getUUID());
            }
        }
        return hurt;
    }

    /**
     * For hits that keep touching (beams, spirals, contact): true at most once every {@link #REPEAT_HIT_TICKS} per
     * player. Counted on touch, so mods whose hurt call returns false can't turn them into a hit every tick.
     */
    public boolean readyForRepeatHit(Player player) {
        Integer last = lastRepeatHit.get(player.getUUID());
        if (last != null && tickCount - last < REPEAT_HIT_TICKS) {
            return false;
        }
        lastRepeatHit.put(player.getUUID(), tickCount);
        return true;
    }

    /** Server only: valid targets in her dimension this game tick. */
    public List<ServerPlayer> hittablePlayers() {
        if (level() instanceof ServerLevel server && server.getGameTime() != hittableTick) {
            hittableTick = server.getGameTime();
            hittable = server.getPlayers(EmpressOfLight::isValidTarget);
        }
        return hittable;
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        noPhysics = true;
        super.tick();
        if (level().isClientSide()) {
            entityData.get(BOSS_BAR).ifPresent(id -> CLIENT_BOSS_BARS.put(id, this));
            byte visual = getVisual();
            if (visual == VISUAL_WINDUP && lastVisual != VISUAL_WINDUP) {
                windupStart = tickCount;
                // Only the phase 2 second dash winds up straight out of a dash.
                windupFast = lastVisual == VISUAL_DASH;
            }
            lastVisual = visual;
            // One afterimage every other tick: the trail looks the same and costs half as much to draw.
            if (visual == VISUAL_DASH && !isDeadOrDying() && tickCount % 2 == 0) {
                ghosts.addFirst(new Ghost(position(), yBodyRot, tickCount));
            }
            while (!ghosts.isEmpty() && tickCount - ghosts.peekLast().tick() > GHOST_TICKS) {
                ghosts.removeLast();
            }
        } else {
            entityData.set(ENRAGED, isEnraged());
        }
    }

    /** Client only: length of the current wind-up in ticks. */
    public int windupTicks() {
        return windupFast ? SECOND_WINDUP_TICKS : WINDUP_TICKS;
    }

    @Override
    protected void tickDeath() {
        setDeltaMovement(Vec3.ZERO);
        deathTime++;
        if (deathTime >= DEATH_TICKS && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(Entity.RemovalReason.KILLED);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!statsApplied) {
            applyStats();
        }
        bossEvent.setProgress(getHealth() / getMaxHealth());
        trackTarget();

        if (mode == Mode.LEAVING) {
            tickLeaving();
            return;
        }
        if (shouldLeave()) {
            startLeaving();
            return;
        }
        if (!isPhaseTwo() && mode != Mode.TRANSITION && mode != Mode.SPAWNING && getHealth() <= getMaxHealth() * 0.5F) {
            startTransition();
        }

        modeTicks++;
        switch (mode) {
            case SPAWNING -> {
                if (modeTicks == 1) {
                    shout(TheEmpress.SOUND_SPAWN.get());
                    burst(60);
                }
                setDeltaMovement(Vec3.ZERO);
                if (modeTicks >= SPAWN_TICKS) {
                    setMode(Mode.INTERVAL);
                }
            }
            case INTERVAL -> {
                hover();
                if (modeTicks >= (isPhaseTwo() ? 7 : 15)) {
                    startNextAttack();
                }
            }
            case ATTACK -> {
                if (target == null) {
                    endAttack();
                } else {
                    stageTicks++;
                    if (tickAttack(target)) {
                        endAttack();
                    }
                }
            }
            case WAIT -> {
                hover();
                if (modeTicks >= waitTicks) {
                    setMode(Mode.INTERVAL);
                }
            }
            case TRANSITION -> tickTransition();
            default -> {
            }
        }
        if (mode != Mode.TRANSITION && mode != Mode.SPAWNING) {
            contactDamage();
            tickLeash();
        }
        entityData.set(FIGHTING, target != null);
        if (target != null && mode != Mode.TRANSITION) {
            Vec3 look = target.position().subtract(position());
            float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
            getLookControl().setLookAt(target, 30.0F, 30.0F);
        }
    }

    private void setMode(Mode next) {
        mode = next;
        modeTicks = 0;
    }

    private void applyStats() {
        statsApplied = true;
        AttributeInstance health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(Config.values(currentTier()).health().get());
        }
        setHealth(getMaxHealth());
        applyArmor();
    }

    private void applyArmor() {
        AttributeInstance armor = getAttribute(Attributes.ARMOR);
        AttributeInstance toughness = getAttribute(Attributes.ARMOR_TOUGHNESS);
        boolean two = isPhaseTwo();
        if (armor != null) {
            armor.setBaseValue((two ? Config.PHASE2_ARMOR : Config.PHASE1_ARMOR).get());
        }
        if (toughness != null) {
            toughness.setBaseValue((two ? Config.PHASE2_TOUGHNESS : Config.PHASE1_TOUGHNESS).get());
        }
    }

    private void trackTarget() {
        if (target != null && (!isValidTarget(target) || target.level() != level()
                || distanceToSqr(target) > Mth.square(Config.LEAVE_DISTANCE.get()))) {
            target = null;
        }
        if (target == null) {
            target = nearestPlayer();
            lastTargetPos = null;
            targetVelocity = Vec3.ZERO;
        }
        if (target != null) {
            Vec3 now = target.position();
            if (lastTargetPos != null) {
                targetVelocity = targetVelocity.lerp(now.subtract(lastTargetPos), 0.5);
            }
            lastTargetPos = now;
        }
    }

    @Nullable
    private Player nearestPlayer() {
        double range = Config.LEAVE_DISTANCE.get();
        Player best = null;
        double bestDistance = range * range;
        for (Player player : level().players()) {
            double distance = distanceToSqr(player);
            if (isValidTarget(player) && distance < bestDistance) {
                best = player;
                bestDistance = distance;
            }
        }
        return best;
    }

    private boolean shouldLeave() {
        if (target != null) {
            noTargetTicks = 0;
            return false;
        }
        noTargetTicks++;
        return noTargetTicks >= Config.LEAVE_SECONDS.get() * 20.0;
    }

    // ---------------------------------------------------------------- movement

    private void steer(Vec3 point, double maxSpeed, double response) {
        Vec3 offset = point.subtract(position());
        double distance = offset.length();
        Vec3 desired = distance < 1.0E-3 ? Vec3.ZERO : offset.scale(Math.min(maxSpeed, distance * 0.25) / distance);
        setDeltaMovement(getDeltaMovement().lerp(desired, response));
    }

    private Vec3 awayFromTarget(Player target) {
        Vec3 away = position().subtract(target.position()).multiply(1, 0, 1);
        return away.lengthSqr() < 1.0E-3 ? new Vec3(1, 0, 0) : away.normalize();
    }

    /** Floats above the target, a bit to the side she's already on. */
    private void hover() {
        if (target == null) {
            setDeltaMovement(getDeltaMovement().scale(0.8));
            return;
        }
        // Keeps up with fast flyers.
        double speed = Math.max(1.2, targetVelocity.length() * 1.4 + 0.3);
        steer(target.position().add(awayFromTarget(target).scale(4.0)).add(0, HOVER_HEIGHT, 0), speed, 0.2);
    }

    private double chaseSpeed(double base) {
        return Math.max(base, targetVelocity.length() * 1.5 + 0.5);
    }

    // ---------------------------------------------------------------- attack cycle

    private void startNextAttack() {
        target = nearestPlayer();
        if (target == null) {
            return;
        }
        Attack[] cycle = isPhaseTwo() ? PHASE_TWO_CYCLE : PHASE_ONE_CYCLE;
        attack = cycle[patternIndex % cycle.length];
        patternIndex = (patternIndex + 1) % cycle.length;
        attackTier = currentTier();
        stage = 0;
        stageTicks = 0;
        setMode(Mode.ATTACK);
    }

    private void endAttack() {
        setVisual(VISUAL_NONE);
        waitTicks = waitAfter(attack);
        setMode(Mode.WAIT);
    }

    private int waitAfter(Attack attack) {
        boolean expert = attackTier.expertBehavior();
        int wait = switch (attack) {
            // In phase 2 the next attack starts while the bolts are still homing.
            case BOLTS_1, BOLTS_2 -> isPhaseTwo() ? 12 : 30;
            case SUN_DANCE -> 40;
            case RAINBOW -> 10;
            case LANCE_2 -> expert ? 13 : 7;
            default -> 7;
        };
        if (isPhaseTwo()) {
            wait -= 5;
        }
        if (expert) {
            wait -= 2;
        }
        return Math.max(0, wait);
    }

    private void nextStage() {
        stage++;
        stageTicks = 0;
    }

    /** Runs one tick of the current attack. Returns true when it's finished. */
    private boolean tickAttack(Player target) {
        boolean expert = attackTier.expertBehavior();
        return switch (attack) {
            case BOLTS_1 -> boltsOne(target, expert);
            case BOLTS_2 -> boltsTwo(target, expert);
            case DASH -> dash(target);
            case SUN_DANCE -> sunDance(target, expert);
            case RAINBOW -> rainbow(target);
            case LANCE_1 -> lanceOne(target, expert);
            case LANCE_2 -> lanceTwo(target, expert);
            case LANCE_3 -> lanceThree(target);
        };
    }

    /** How many of count projectiles should exist after tick t of a spawn window of length duration. */
    private static int spawnedBy(int count, int t, int duration) {
        return Math.min(count, count * Math.max(0, t) / duration);
    }

    private boolean boltsOne(Player target, boolean expert) {
        int duration = 20;
        int count = scaledCount(expert ? 45 : 30);
        int t = stageTicks;
        hover();
        if (t == 1) {
            shout(TheEmpress.SOUND_BOLT.get());
        }
        double offset = expert && isPhaseTwo() ? 3.0 : 0.5;
        for (int i = spawnedBy(count, t - 1, duration); i < spawnedBy(count, t, duration); i++) {
            Vec3 dir = randomDirection();
            spawnBolt(target, center().add(dir.scale(offset)), dir.scale(scaledSpeed(0.9)), (float) i / count);
        }
        return t >= duration;
    }

    private boolean boltsTwo(Player target, boolean expert) {
        int duration = 17;
        int count = scaledCount(expert ? 16 : 12);
        int t = stageTicks;
        hover();
        if (t == 1) {
            shout(TheEmpress.SOUND_BOLT_2.get());
            baseAngle = random.nextFloat() * Mth.TWO_PI;
        }
        for (int i = spawnedBy(count, t - 1, duration); i < spawnedBy(count, t, duration); i++) {
            // Growing angles turn clockwise seen from above.
            float angle = baseAngle + i * Mth.TWO_PI / count;
            Vec3 dir = new Vec3(Mth.cos(angle), 0.3, Mth.sin(angle)).normalize();
            spawnBolt(target, center().add(dir), dir.scale(scaledSpeed(0.8)), (float) i / count);
        }
        return t >= duration;
    }

    /** A quick ring of bolts, used on top of other attacks in phase 2. */
    private void boltRing(Player target, int count) {
        float start = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float angle = start + i * Mth.TWO_PI / count;
            Vec3 dir = new Vec3(Mth.cos(angle), 0.4, Mth.sin(angle)).normalize();
            spawnBolt(target, center().add(dir), dir.scale(scaledSpeed(0.7)), (float) i / count);
        }
        shout(TheEmpress.SOUND_BOLT_2.get());
    }

    private void spawnBolt(Player target, Vec3 at, Vec3 velocity, float hue) {
        PrismaticBolt bolt = new PrismaticBolt(TheEmpress.PRISMATIC_BOLT.get(), level());
        int delay = 15 + random.nextInt(10);
        boolean two = isPhaseTwo();
        bolt.setup(this, hue, delay + (two ? 160 : 120));
        // Phase 2 bolts fly faster and turn harder.
        bolt.launch(velocity, delay, target, scaledSpeed(two ? 1.0 : 0.8), two ? 0.09 : 0.06);
        bolt.setPos(at);
        level().addFreshEntity(bolt);
    }

    private Vec3 randomDirection() {
        Vec3 v;
        do {
            v = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
        } while (v.lengthSqr() < 1.0E-4);
        return v.normalize();
    }

    private boolean dash(Player target) {
        switch (stage) {
            case 0 -> {
                // Move to one side of the target, level with them.
                if (stageTicks == 1) {
                    Vec3 toTarget = target.position().subtract(position()).multiply(1, 0, 1);
                    frameSide = toTarget.lengthSqr() < 1.0E-3 ? new Vec3(0, 0, 1) : new Vec3(-toTarget.z, 0, toTarget.x).normalize();
                    side = random.nextBoolean() ? 1.0 : -1.0;
                    secondDash = false;
                }
                anchor = dashAnchor(target);
                steer(anchor, chaseSpeed(2.5), 0.4);
                if (position().distanceTo(anchor) < 1.5 || stageTicks >= 25) {
                    nextStage();
                    setVisual(VISUAL_WINDUP);
                    shout(TheEmpress.SOUND_DASH.get());
                    if (isPhaseTwo()) {
                        boltRing(target, scaledCount(8));
                    }
                }
            }
            case 1 -> {
                // Spins with afterimages. Can't be hurt.
                if (secondDash) {
                    setDeltaMovement(getDeltaMovement().scale(0.5));
                } else {
                    steer(dashAnchor(target), 1.0, 0.3);
                }
                if (stageTicks >= (secondDash ? SECOND_WINDUP_TICKS : WINDUP_TICKS)) {
                    // Faster dash against fast targets, aimed where they'll be when she arrives.
                    dashSpeed = Mth.clamp(targetVelocity.length() * 1.5 + 1.0, 1.5, 3.0) * Config.SPEED_SCALE.get();
                    double arrival = chest(target).distanceTo(center()) / dashSpeed;
                    dashAim = chest(target).add(targetVelocity.scale(arrival));
                    Vec3 aim = dashAim.subtract(center());
                    dashDirection = aim.lengthSqr() < 1.0E-3 ? frameSide.scale(-side) : aim.normalize();
                    setVisual(VISUAL_DASH);
                    nextStage();
                }
            }
            default -> {
                setDeltaMovement(dashDirection.scale(dashSpeed));
                // Ends a little past where she aimed instead of flying off.
                double past = center().subtract(dashAim).dot(dashDirection);
                if (stageTicks >= 30 || past > 12.0) {
                    setDeltaMovement(dashDirection.scale(0.3));
                    if (isPhaseTwo() && !secondDash) {
                        // Phase 2: turns around and dashes again from where she stopped.
                        secondDash = true;
                        stage = 1;
                        stageTicks = 0;
                        setVisual(VISUAL_WINDUP);
                        shout(TheEmpress.SOUND_DASH.get());
                        return false;
                    }
                    return true;
                }
            }
        }
        return false;
    }

    private Vec3 dashAnchor(Player target) {
        return chest(target).add(frameSide.scale(side * 16.0)).subtract(0, getBbHeight() * 0.5, 0);
    }

    private boolean sunDance(Player target, boolean expert) {
        if (stage == 0) {
            // Get level with the target and close, so the beams sweep through them.
            anchor = target.position().add(awayFromTarget(target).scale(5.0)).subtract(0, 0.7, 0);
            steer(anchor, chaseSpeed(2.0), 0.35);
            if (position().distanceTo(anchor) < 1.0 || stageTicks >= 25) {
                nextStage();
                baseAngle = random.nextFloat() * Mth.TWO_PI;
            }
            return false;
        }
        setDeltaMovement(getDeltaMovement().scale(0.5));
        int beams = expert ? 8 : 6;
        float gap = Mth.TWO_PI / beams;
        int set = (stageTicks - 1) / 60;
        if ((stageTicks - 1) % 60 == 0 && set < 3) {
            shout(TheEmpress.SOUND_SUN_DANCE.get());
            // Two rings of beams turning opposite ways: one close to flat, one close to upright,
            // so going over or under doesn't dodge it.
            Vec3 flatAxis = new Vec3(random.nextGaussian() * 0.4, 1.0, random.nextGaussian() * 0.4).normalize();
            Vec3[] axes = {flatAxis, perpendicular(flatAxis)};
            for (int ring = 0; ring < axes.length; ring++) {
                Vec3 u = perpendicular(axes[ring]);
                Vec3 v = axes[ring].cross(u);
                float turn = gap * 0.75F / 60.0F * (ring == 0 ? 1.0F : -1.0F) * Config.SPEED_SCALE.get().floatValue();
                for (int i = 0; i < beams; i++) {
                    SunDanceBeam beam = new SunDanceBeam(TheEmpress.SUN_DANCE.get(), level());
                    beam.setup(this, (float) i / beams + ring * 0.5F, 60);
                    beam.launch(u, v, baseAngle + set * gap / 3.0F + i * gap, turn, 60);
                    beam.setPos(center());
                    level().addFreshEntity(beam);
                }
            }
        }
        if (isPhaseTwo() && stageTicks % 20 == 10 && stageTicks < 180) {
            // Phase 2: lances from the sides on top of the beams.
            int count = scaledCount(3);
            for (int i = 0; i < count; i++) {
                Vec3 sideways = target.getLookAngle().cross(UP);
                sideways = sideways.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : sideways.normalize();
                Vec3 point = target.getEyePosition().add(sideways.scale(random.nextBoolean() ? 11.0 : -11.0)).add(jitter(3.0));
                double speed = scaledSpeed(2.4);
                spawnLance(point, lanceAim(target, point, i, speed).subtract(point), lanceTelegraph(), speed, 30, random.nextFloat(), i == 0);
            }
        }
        return stageTicks >= 180;
    }

    private boolean rainbow(Player target) {
        if (stage == 0) {
            // Drop to the target's level so the spirals sweep through them.
            anchor = target.position().add(awayFromTarget(target).scale(6.0)).subtract(0, getBbHeight() * 0.5 - 1.0, 0);
            steer(anchor, chaseSpeed(2.0), 0.35);
            if (position().distanceTo(anchor) < 1.0 || stageTicks >= 15) {
                nextStage();
                baseAngle = random.nextFloat() * Mth.TWO_PI;
                frameForward = awayFromTarget(target).scale(-1.0);
                frameSide = new Vec3(-frameForward.z, 0, frameForward.x);
                shout(TheEmpress.SOUND_RAINBOW.get());
            }
            return false;
        }
        setDeltaMovement(getDeltaMovement().scale(0.5));
        int duration = 14;
        if (stage == 1) {
            rainbowBall(stageTicks, duration, scaledCount(18), 16.0F, 2.0F, 220, 0.0);
            if (stageTicks >= duration) {
                if (!isPhaseTwo()) {
                    return true;
                }
                nextStage();
            }
            return false;
        }
        // Phase 2: a second, smaller ball spinning the other way.
        if (stageTicks == 20) {
            shout(TheEmpress.SOUND_RAINBOW.get());
        }
        rainbowBall(stageTicks - 20, duration, scaledCount(12), 10.0F, -2.0F, 160, 0.5);
        return stageTicks >= 20 + duration;
    }

    /** Casts part of a ball of spirals; t is the tick within its spawn window. */
    private void rainbowBall(int t, int duration, int count, float radius, float turns, int life, double tiltOffset) {
        Vec3 from = center();
        for (int i = spawnedBy(count, t - 1, duration); i < spawnedBy(count, t, duration); i++) {
            EverlastingRainbow rainbow = new EverlastingRainbow(TheEmpress.EVERLASTING_RAINBOW.get(), level());
            rainbow.setup(this, (float) i / count, life);
            // Every spiral has its own plane, all sharing the line towards the target: together they
            // make a ball that grows and shrinks instead of a flat disc.
            double tilt = Math.PI * (i + tiltOffset) / count;
            Vec3 v = frameSide.scale(Math.cos(tilt)).add(UP.scale(Math.sin(tilt)));
            rainbow.launch(from, frameForward, v, baseAngle + i * Mth.TWO_PI / count, radius, turns, life);
            level().addFreshEntity(rainbow);
        }
    }

    private boolean lanceOne(Player target, boolean expert) {
        int duration = 33;
        int count = scaledCount(expert ? 36 : 30);
        int t = stageTicks;
        double speed = scaledSpeed(expert ? 2.4 : 2.0);
        hover();
        if (t == 1) {
            Vec3 move = targetVelocity.multiply(1, 0, 1);
            lanceFromAbove = move.lengthSqr() < 0.08 * 0.08;
            lanceMove = lanceFromAbove ? Vec3.ZERO : move.normalize();
        }
        float[] angles = expert ? new float[]{-35, -12, 0, 12, 35} : new float[]{-35, -12, 12, 35};
        for (int i = spawnedBy(count, t - 1, duration); i < spawnedBy(count, t, duration); i++) {
            float angle = angles[i % angles.length] * Mth.DEG_TO_RAD;
            Vec3 point;
            if (lanceFromAbove) {
                // Standing still: they come from above.
                float around = angle * 4.0F + i * 0.7F;
                point = target.position().add(Mth.cos(around) * 5.0, LANCE_DISTANCE, Mth.sin(around) * 5.0);
            } else {
                // From behind where the target is running, spread in an arc.
                Vec3 back = lanceMove.scale(-1.0);
                Vec3 spread = new Vec3(back.x * Mth.cos(angle) - back.z * Mth.sin(angle), 0, back.x * Mth.sin(angle) + back.z * Mth.cos(angle));
                point = target.position().add(spread.scale(LANCE_DISTANCE)).add(0, 1.0 + random.nextDouble() * 3.0, 0);
            }
            if (!lanceFromAbove && targetVelocity.length() > 0.5 && i % 3 == 0) {
                // Fast flyers also get some from straight ahead.
                Vec3 spread = new Vec3(lanceMove.x * Mth.cos(angle) - lanceMove.z * Mth.sin(angle), 0, lanceMove.x * Mth.sin(angle) + lanceMove.z * Mth.cos(angle));
                point = target.position().add(spread.scale(LANCE_DISTANCE)).add(0, 1.0 + random.nextDouble() * 3.0, 0);
            }
            point = point.add(jitter(1.5));
            int telegraph = lanceTelegraph() + volleyDelay(i, count, duration, 5, t);
            spawnLance(point, lanceAim(target, point, i, speed).subtract(point), telegraph, speed, 30, (float) i / count, i % 5 == 0);
        }
        return t >= duration;
    }

    private boolean lanceTwo(Player target, boolean expert) {
        int duration = 80;
        int waves = expert ? 6 : 4;
        int t = stageTicks;
        hover();
        if (t == 1) {
            Vec3 forward = target.position().subtract(position()).multiply(1, 0, 1);
            frameForward = forward.lengthSqr() < 1.0E-3 ? new Vec3(1, 0, 0) : forward.normalize();
            frameSide = new Vec3(-frameForward.z, 0, frameForward.x);
        }
        Vec3 s = frameSide;
        // Across, then diagonals from above (and from below on Expert/Master).
        Vec3[] directions = expert
                ? new Vec3[]{s, s.scale(-1), s.scale(0.6).subtract(UP), s.scale(-0.6).subtract(UP), s.scale(0.6).add(UP), s.scale(-0.6).add(UP)}
                : new Vec3[]{s, s.scale(-1), s.scale(0.8).subtract(UP), s.scale(-0.8).subtract(UP)};
        double speed = scaledSpeed(2.2);
        for (int wave = 0; wave < waves; wave++) {
            if (t - 1 == wave * duration / waves) {
                Vec3 dir = directions[wave].normalize();
                Vec3 u = dir.cross(frameForward).normalize();
                Vec3 w = u.cross(dir).normalize();
                Vec3 chest = chest(target);
                shout(TheEmpress.SOUND_LANCE.get());
                float hue = wave / (float) waves;
                // Tight wall, then a second layer just behind it covering the first one's gaps.
                lanceWall(chest.subtract(dir.scale(LANCE_DISTANCE)), dir, u, w, 7, 4, 0.0, hue, speed);
                lanceWall(chest.subtract(dir.scale(LANCE_DISTANCE + 2.5)), dir, u, w, 6, 3, WALL_SPACING * 0.5, hue + 0.2F, speed);
                // And a smaller wall crossing them at a right angle.
                Vec3 dir2 = u;
                Vec3 u2 = dir2.cross(frameForward).normalize();
                Vec3 w2 = u2.cross(dir2).normalize();
                lanceWall(chest.subtract(dir2.scale(LANCE_DISTANCE)), dir2, u2, w2, 4, 3, WALL_SPACING * 0.5, hue + 0.5F, speed);
            }
        }
        return t >= duration;
    }

    /** A flat grid of lances centered on middle, all flying along dir. */
    private void lanceWall(Vec3 middle, Vec3 dir, Vec3 u, Vec3 w, int columns, int rows, double shift, float hue, double speed) {
        int telegraph = lanceTelegraph();
        int n = 0;
        for (int column = 0; column < columns; column++) {
            for (int row = 0; row < rows; row++) {
                double x = (column - (columns - 1) * 0.5) * WALL_SPACING + shift;
                double y = (row - (rows - 1) * 0.5) * WALL_SPACING + shift;
                Vec3 point = middle.add(u.scale(x)).add(w.scale(y)).add(jitter(0.2));
                spawnLance(point, dir, telegraph, speed, 30, hue + n * 0.01F, false);
                n++;
            }
        }
    }

    private boolean lanceThree(Player target) {
        int duration = 33;
        int count = scaledCount(24);
        int t = stageTicks;
        double speed = scaledSpeed(2.4);
        hover();
        for (int i = spawnedBy(count, t - 1, duration); i < spawnedBy(count, t, duration); i++) {
            Vec3 look = target.getLookAngle();
            Vec3 point;
            if (i % 3 == 2) {
                // Every third from the side, so they box the target in.
                Vec3 sideways = look.cross(UP);
                sideways = sideways.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : sideways.normalize();
                point = target.getEyePosition().add(sideways.scale(i % 2 == 0 ? LANCE_DISTANCE : -LANCE_DISTANCE)).add(jitter(3.0));
            } else {
                // Behind the target's back.
                point = target.getEyePosition().subtract(look.scale(LANCE_DISTANCE)).add(jitter(4.0));
            }
            int telegraph = lanceTelegraph() + volleyDelay(i, count, duration, 4, t);
            spawnLance(point, lanceAim(target, point, i, speed).subtract(point), telegraph, speed, 30, (float) i / count, i % 4 == 0);
        }
        return t >= duration;
    }

    /**
     * Where a lance aims: every other one at where the target is now, the rest at where they're heading,
     * so moving one way never dodges them all.
     */
    private Vec3 lanceAim(Player target, Vec3 from, int index, double speed) {
        Vec3 chest = chest(target);
        if (index % 2 == 0) {
            return chest;
        }
        double lead = lanceTelegraph() + chest.distanceTo(from) / speed;
        return chest.add(targetVelocity.scale(lead));
    }

    private int lanceTelegraph() {
        int base = isPhaseTwo() ? 15 : 20;
        return Math.max(4, (int) Math.round(base * Config.TELEGRAPH_SCALE.get()));
    }

    /** First tick (of the spawn window) on which projectile j of count exists. */
    private static int spawnTick(int j, int count, int duration) {
        return (int) Math.ceil((j + 1) * (double) duration / count);
    }

    /** Extra warning time so lance i fires together with the last lance of its group. */
    private static int volleyDelay(int i, int count, int duration, int group, int now) {
        int last = Math.min(count - 1, (i / group + 1) * group - 1);
        return Math.max(0, spawnTick(last, count, duration) - now);
    }

    private int scaledCount(int base) {
        return Math.max(1, Math.round(base * Config.COUNT_SCALE.get().floatValue()));
    }

    private double scaledSpeed(double base) {
        return base * Config.SPEED_SCALE.get();
    }

    /** Some unit vector at a right angle to axis (which must be a unit vector). */
    private Vec3 perpendicular(Vec3 axis) {
        Vec3 p;
        do {
            Vec3 r = randomDirection();
            p = r.subtract(axis.scale(r.dot(axis)));
        } while (p.lengthSqr() < 1.0E-3);
        return p.normalize();
    }

    private Vec3 jitter(double size) {
        return new Vec3((random.nextDouble() * 2 - 1) * size, (random.nextDouble() * 2 - 1) * size, (random.nextDouble() * 2 - 1) * size);
    }

    private void spawnLance(Vec3 at, Vec3 direction, int telegraph, double speed, int flight, float hue, boolean sound) {
        Vec3 dir = direction.lengthSqr() < 1.0E-4 ? new Vec3(0, -1, 0) : direction.normalize();
        EtherealLance lance = new EtherealLance(TheEmpress.ETHEREAL_LANCE.get(), level());
        lance.setup(this, hue - Mth.floor(hue), telegraph + flight);
        lance.launch(at, dir, telegraph, speed, flight);
        level().addFreshEntity(lance);
        if (sound) {
            level().playSound(null, at.x, at.y, at.z, TheEmpress.SOUND_LANCE.get(), SoundSource.HOSTILE, 2.0F, 1.0F);
        }
    }

    // ---------------------------------------------------------------- leash

    private boolean isFighter(Player player) {
        Integer hit = lastHitBy.get(player.getUUID());
        return player == target || hit != null && tickCount - hit < FIGHTER_TICKS;
    }

    /** Fighters who fly too far away get lance walls ahead of them, aimed back at them. */
    private void tickLeash() {
        lastHitBy.values().removeIf(tick -> tickCount - tick >= FIGHTER_TICKS);
        lastRepeatHit.values().removeIf(tick -> tickCount - tick >= REPEAT_HIT_TICKS);
        if (!Config.LEASH.get()) {
            leashed.clear();
            return;
        }
        double radius = Config.LEASH_RADIUS.get();
        double maxRange = Config.LEAVE_DISTANCE.get();
        Vec3 c = center();
        for (Player player : level().players()) {
            UUID id = player.getUUID();
            double distance = chest(player).distanceTo(c);
            if (!isValidTarget(player) || !isFighter(player) || distance <= radius || distance > maxRange) {
                leashed.remove(id);
                continue;
            }
            LeashState state = leashed.computeIfAbsent(id, key -> new LeashState());
            Vec3 now = player.position();
            if (state.lastPos != null) {
                state.velocity = state.velocity.lerp(now.subtract(state.lastPos), 0.5);
            }
            state.lastPos = now;
            state.outside++;
            if (state.outside >= state.nextVolley) {
                leashVolley(player, state.velocity, distance - radius);
                // Every 2 s at first, down to every second the longer they stay out.
                state.nextVolley = state.outside + Math.max(20, 40 - state.outside / 10);
            }
        }
        leashed.keySet().removeIf(id -> level().getPlayerByUUID(id) == null);
    }

    private void leashVolley(Player player, Vec3 velocity, double beyond) {
        int telegraph = Math.max(4, (int) Math.round(LEASH_TELEGRAPH * Config.TELEGRAPH_SCALE.get()));
        Vec3 predicted = chest(player).add(velocity.scale(telegraph + 8));
        Vec3 out = predicted.subtract(center());
        Vec3 d = out.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : out.normalize();
        Vec3 u = d.cross(UP);
        u = u.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : u.normalize();
        Vec3 w = u.cross(d).normalize();
        Vec3 middle = predicted.add(d.scale(16.0));
        // Wider wall the further out they are.
        int half = beyond > 16.0 ? 2 : 1;
        float hue = random.nextFloat();
        int n = 0;
        for (int column = -half; column <= half; column++) {
            for (int row = -half; row <= half; row++) {
                Vec3 offset = column == 0 && row == 0 ? Vec3.ZERO : jitter(0.4);
                Vec3 point = middle.add(u.scale(column * 2.4)).add(w.scale(row * 2.4)).add(offset);
                spawnLance(point, d.scale(-1.0), telegraph, scaledSpeed(2.2), 25, hue + n * 0.04F, n == 0);
                n++;
            }
        }
    }

    // ---------------------------------------------------------------- contact

    private void contactDamage() {
        boolean dashing = getVisual() == VISUAL_DASH;
        // Her box is only her body; widened so the wings hurt too, like they look.
        List<Player> touching = level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(1.5, 0.25, 1.5), EmpressOfLight::isValidTarget);
        for (Player player : touching) {
            if (readyForRepeatHit(player)) {
                player.hurt(damage(dashing ? EmpressDamage.DASH : EmpressDamage.CONTACT, this), attackDamage(dashing ? Hit.DASH : Hit.CONTACT));
            }
        }
    }

    // ---------------------------------------------------------------- phase two

    private void startTransition() {
        setVisual(VISUAL_NONE);
        setMode(Mode.TRANSITION);
    }

    private void tickTransition() {
        if (modeTicks == 1) {
            burst(40);
        }
        setDeltaMovement(modeTicks <= 15 ? new Vec3(0, 0.3, 0) : Vec3.ZERO);
        if (modeTicks == 15) {
            burst(60);
            setInvisible(true);
        }
        if (modeTicks == 40) {
            // Reappear above where the target is heading, but not so far ahead that it could be unloaded ground.
            Vec3 lead = targetVelocity.scale(20.0);
            if (lead.length() > REAPPEAR_MAX_LEAD) {
                lead = lead.normalize().scale(REAPPEAR_MAX_LEAD);
            }
            Vec3 where = target != null
                    ? target.position().add(lead).add(0, HOVER_HEIGHT, 0)
                    : position();
            teleportTo(where.x, where.y, where.z);
            setInvisible(false);
            // She comes back already transformed: tendrils and phase 2 colors.
            entityData.set(PHASE_TWO, true);
            shout(TheEmpress.SOUND_SPAWN.get());
            burst(80);
        }
        if (modeTicks >= TRANSITION_TICKS) {
            applyArmor();
            patternIndex = 0;
            setMode(Mode.INTERVAL);
        }
    }

    // ---------------------------------------------------------------- leaving

    private void startLeaving() {
        setVisual(VISUAL_NONE);
        setMode(Mode.LEAVING);
        bossEvent.setVisible(false);
    }

    private void tickLeaving() {
        modeTicks++;
        setDeltaMovement(new Vec3(0, 0.6, 0));
        if (modeTicks == 30) {
            burst(60);
            setInvisible(true);
        }
        if (modeTicks >= LEAVE_TICKS) {
            discard();
        }
    }

    // ---------------------------------------------------------------- effects

    private void shout(SoundEvent sound) {
        level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, 4.0F, 1.0F);
    }

    /** Rainbow sparkle burst around her. */
    private void burst(int count) {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        Vec3 c = center();
        for (int i = 0; i < count; i++) {
            int rgb = Mth.hsvToRgb(random.nextFloat(), 0.6F, 1.0F);
            Vector3f color = new Vector3f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
            Vec3 dir = randomDirection().scale(1.5 + random.nextDouble() * 2.5);
            server.sendParticles(new DustParticleOptions(color, 2.0F), c.x + dir.x, c.y + dir.y, c.z + dir.z, 1, 0, 0, 0, 0);
        }
        server.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, count / 3, 1.5, 2.0, 1.5, 0.15);
    }

    // ---------------------------------------------------------------- death, loot, compat

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server && ModList.get().isLoaded("confluence") && Config.FAE_FLAYER.get()) {
            AdvancementHolder advancement = server.getServer().getAdvancements().get(FAE_FLAYER);
            if (advancement != null) {
                // Only players who hit her during the fight and are still close.
                for (ServerPlayer player : server.getPlayers(p -> attackers.contains(p.getUUID()) && p.distanceToSqr(this) < 96.0 * 96.0)) {
                    player.getAdvancements().award(advancement, "never");
                }
            }
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (!ModList.get().isLoaded("confluence")) {
            return;
        }
        dropFrom(level, CONFLUENCE_LOOT, source);
        if (!nightDamage || Config.TERRAPRISMA_ALWAYS.get()) {
            dropFrom(level, CONFLUENCE_DAYTIME_LOOT, source);
        }
    }

    private void dropFrom(ServerLevel level, ResourceKey<LootTable> key, DamageSource source) {
        LootTable table = level.getServer().reloadableRegistries().getLootTable(key);
        LootParams.Builder builder = new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, this)
                .withParameter(LootContextParams.ORIGIN, position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
        if (lastHurtByPlayer != null) {
            builder = builder.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, lastHurtByPlayer).withLuck(lastHurtByPlayer.getLuck());
        }
        table.getRandomItems(builder.create(LootContextParamSets.ENTITY), this::spawnAtLocation);
    }

    // ---------------------------------------------------------------- boss bar

    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        CLIENT_BOSS_BARS.values().remove(this);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        bossEvent.setName(getDisplayName());
    }

    // ---------------------------------------------------------------- save

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("StatsApplied", statsApplied);
        tag.putBoolean("PhaseTwo", isPhaseTwo());
        tag.putBoolean("NightDamage", nightDamage);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        statsApplied = tag.getBoolean("StatsApplied");
        entityData.set(PHASE_TWO, tag.getBoolean("PhaseTwo"));
        nightDamage = tag.getBoolean("NightDamage");
        if (statsApplied) {
            applyArmor();
            // A reloaded fight picks the cycle up again instead of replaying her entrance.
            mode = Mode.INTERVAL;
        }
        if (hasCustomName()) {
            bossEvent.setName(getDisplayName());
        }
    }

    // ---------------------------------------------------------------- animation

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            if (isDeadOrDying()) {
                state.getController().setAnimationSpeed(1.0);
                return state.setAndContinue(DEATH);
            }
            if (getVisual() == VISUAL_WINDUP) {
                state.getController().setAnimationSpeed((double) WINDUP_TICKS / windupTicks());
                return state.setAndContinue(DASH_WINDUP);
            }
            state.getController().setAnimationSpeed(1.0);
            return state.setAndContinue(isFighting() ? BATTLE : IDLE);
        }));
        // Only moves the tendril bones, so it runs alongside every body animation.
        controllers.add(new AnimationController<>(this, "tendrils", 0, state ->
                isPhaseTwo() ? state.setAndContinue(TENDRILS) : PlayState.STOP));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}

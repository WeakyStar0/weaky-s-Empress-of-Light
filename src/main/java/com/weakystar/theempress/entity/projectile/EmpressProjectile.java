package com.weakystar.theempress.entity.projectile;

import com.weakystar.theempress.Config;
import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Base for everything she fires. Flies through blocks, only hurts players, and disappears when she dies or leaves.
 * Movement is computed the same way on both sides from the spawn data, so it stays smooth on clients.
 */
public abstract class EmpressProjectile extends Entity implements IEntityWithComplexSpawn {
    protected int ownerId = -1;
    protected float hue;
    /** Fired while she was enraged: drawn bright yellow instead of rainbow. */
    protected boolean enraged;
    private static final float ENRAGED_HUE = 0.15F;
    protected int life = 100;
    /** Drawn size and hit size multiplier, from the config when fired. */
    protected float size = 1.0F;
    private final Set<UUID> alreadyHit = new HashSet<>();

    protected EmpressProjectile(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public void setup(EmpressOfLight owner, float hue, int life) {
        this.ownerId = owner.getId();
        this.hue = hue;
        this.enraged = owner.isEnraged();
        this.life = life;
        this.size = Config.HITBOX_SCALE.get().floatValue();
    }

    public float getSize() {
        return size;
    }

    public float getHue() {
        return enraged ? ENRAGED_HUE : hue;
    }

    public boolean isEnraged() {
        return enraged;
    }

    public int getLife() {
        return life;
    }

    @Nullable
    public EmpressOfLight getOwner() {
        return level().getEntity(ownerId) instanceof EmpressOfLight empress ? empress : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            EmpressOfLight owner = getOwner();
            if (owner == null || owner.isRemoved() || owner.isDeadOrDying() || tickCount >= life) {
                discard();
                return;
            }
        } else if (tickCount >= life) {
            discard();
            return;
        }
        move(tickCount);
        if (!level().isClientSide()) {
            hurtPlayers(getOwner());
        }
    }

    /** Sets the position for this tick. Runs on both sides. */
    protected abstract void move(int age);

    /** Server only: checks hits and calls {@link #hit}. */
    protected abstract void hurtPlayers(EmpressOfLight owner);

    /** True when the segment a-b passes within radius of the player's hitbox. */
    protected static boolean touches(ServerPlayer player, Vec3 a, Vec3 b, double radius) {
        AABB box = player.getBoundingBox().inflate(radius);
        return box.contains(a) || box.contains(b) || box.clip(a, b).isPresent();
    }

    protected Iterable<ServerPlayer> targets(EmpressOfLight owner) {
        return owner.level() instanceof net.minecraft.server.level.ServerLevel server
                ? server.getPlayers(EmpressOfLight::isValidTarget)
                : java.util.List.of();
    }

    /**
     * Hurts the player. With once=true each player is hit at most once by this projectile;
     * otherwise normal hurt cooldown decides.
     */
    protected boolean hit(ServerPlayer player, EmpressOfLight owner, ResourceKey<DamageType> type, float damage, boolean once) {
        if (once && alreadyHit.contains(player.getUUID())) {
            return false;
        }
        DamageSource source = owner.damage(type, this);
        boolean hurt = player.hurt(source, damage);
        if (hurt && once) {
            alreadyHit.add(player.getUUID());
        }
        return hurt;
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(ownerId);
        buf.writeFloat(hue);
        buf.writeVarInt(life);
        buf.writeFloat(size);
        buf.writeBoolean(enraged);
        writeExtra(buf);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        ownerId = buf.readVarInt();
        hue = buf.readFloat();
        life = buf.readVarInt();
        size = buf.readFloat();
        enraged = buf.readBoolean();
        readExtra(buf);
    }

    protected abstract void writeExtra(RegistryFriendlyByteBuf buf);

    protected abstract void readExtra(RegistryFriendlyByteBuf buf);

    protected static void writeVec(RegistryFriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    protected static Vec3 readVec(RegistryFriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160.0 * 160.0;
    }
}

package com.weakystar.theempress.entity.projectile;

import com.weakystar.theempress.entity.EmpressDamage;
import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A star that spirals out from where she cast it, then back in, leaving a light trail.
 * Each one spirals in its own plane. Only the head and the fresh part of the trail hurt.
 */
public class EverlastingRainbow extends EmpressProjectile {
    public static final int TRAIL_TICKS = 40;
    /** Drawn trail width at the head (size 1); it narrows to a fifth of that at the end. */
    public static final float TRAIL_WIDTH = 1.2F;
    /** The very end of the trail is too faint to see, so it doesn't hurt. */
    private static final double HARMFUL_PART = 0.85;
    /** Hit radius at size 1, matching the drawn star. */
    public static final double HEAD_RADIUS = 0.6;

    private Vec3 center = Vec3.ZERO;
    private Vec3 u = new Vec3(1, 0, 0);
    private Vec3 v = new Vec3(0, 0, 1);
    private float startAngle;
    private float maxRadius = 16.0F;
    private float turns = 2.0F;

    public EverlastingRainbow(EntityType<?> type, Level level) {
        super(type, level);
    }

    /** The spiral lies in the plane of u and v (unit vectors at right angles), turning from u towards v. */
    public void launch(Vec3 center, Vec3 u, Vec3 v, float startAngle, float maxRadius, float turns, int life) {
        this.turns = turns;
        this.center = center;
        this.u = u;
        this.v = v;
        this.startAngle = startAngle;
        this.maxRadius = maxRadius;
        this.life = life;
        setPos(center);
    }

    /** Head position at any age, also used for the trail. */
    public Vec3 at(double age) {
        double t = Math.max(0.0, Math.min(age, life));
        double radius = maxRadius * Math.sin(Math.PI * t / life);
        double angle = startAngle + turns * 2.0 * Math.PI * t / life;
        return center.add(u.scale(Math.cos(angle) * radius)).add(v.scale(Math.sin(angle) * radius));
    }

    @Override
    protected void move(int age) {
        setPos(at(age));
    }

    @Override
    protected void hurtPlayers(EmpressOfLight owner) {
        float damage = owner.attackDamage(EmpressOfLight.Hit.EVERLASTING_RAINBOW);
        for (ServerPlayer player : targets(owner)) {
            boolean touched = touches(player, at(tickCount - 1), at(tickCount), HEAD_RADIUS * size);
            // The whole visible trail hurts, as wide as it's drawn (the bright core of the ribbon).
            for (int back = 0; !touched && back < TRAIL_TICKS * HARMFUL_PART && tickCount - back - 2 >= 0; back += 2) {
                double k = (back + 1.0) / TRAIL_TICKS;
                double radius = TRAIL_WIDTH * size * (1.0 - k * 0.8) * 0.4;
                touched = touches(player, at(tickCount - back), at(tickCount - back - 2), radius);
            }
            if (touched) {
                hit(player, owner, EmpressDamage.EVERLASTING_RAINBOW, damage, false);
            }
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return new AABB(center, center).inflate(maxRadius + 2.0);
    }

    @Override
    protected void writeExtra(RegistryFriendlyByteBuf buf) {
        writeVec(buf, center);
        writeVec(buf, u);
        writeVec(buf, v);
        buf.writeFloat(startAngle);
        buf.writeFloat(maxRadius);
        buf.writeFloat(turns);
    }

    @Override
    protected void readExtra(RegistryFriendlyByteBuf buf) {
        center = readVec(buf);
        u = readVec(buf);
        v = readVec(buf);
        startAngle = buf.readFloat();
        maxRadius = buf.readFloat();
        turns = buf.readFloat();
        setPos(center);
    }
}

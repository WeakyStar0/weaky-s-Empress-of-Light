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
 * A star that spirals out clockwise (seen from above) from where she cast it, then back in,
 * leaving a light trail. Only the head and the fresh part of the trail hurt.
 */
public class EverlastingRainbow extends EmpressProjectile {
    public static final int TRAIL_TICKS = 40;
    private static final int HARMFUL_TRAIL_TICKS = 20;
    private static final double TURNS = 1.5;
    private static final double HEAD_RADIUS = 0.5;
    private static final double TRAIL_RADIUS = 0.4;

    private Vec3 center = Vec3.ZERO;
    private float startAngle;
    private float maxRadius = 16.0F;

    public EverlastingRainbow(EntityType<?> type, Level level) {
        super(type, level);
    }

    public void launch(Vec3 center, float startAngle, float maxRadius, int life) {
        this.center = center;
        this.startAngle = startAngle;
        this.maxRadius = maxRadius;
        this.life = life;
        setPos(center);
    }

    /** Head position at any age, also used for the trail. */
    public Vec3 at(double age) {
        double t = Math.max(0.0, Math.min(age, life));
        double radius = maxRadius * Math.sin(Math.PI * t / life);
        double angle = startAngle + TURNS * 2.0 * Math.PI * t / life;
        return center.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
    }

    @Override
    protected void move(int age) {
        setPos(at(age));
    }

    @Override
    protected void hurtPlayers(EmpressOfLight owner) {
        float damage = owner.attackDamage(EmpressOfLight.Hit.EVERLASTING_RAINBOW);
        for (ServerPlayer player : targets(owner)) {
            boolean touched = touches(player, at(tickCount - 1), at(tickCount), HEAD_RADIUS);
            for (int back = 0; !touched && back < HARMFUL_TRAIL_TICKS && tickCount - back - 2 >= 0; back += 2) {
                touched = touches(player, at(tickCount - back), at(tickCount - back - 2), TRAIL_RADIUS);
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
        buf.writeFloat(startAngle);
        buf.writeFloat(maxRadius);
    }

    @Override
    protected void readExtra(RegistryFriendlyByteBuf buf) {
        center = readVec(buf);
        startAngle = buf.readFloat();
        maxRadius = buf.readFloat();
        setPos(center);
    }
}

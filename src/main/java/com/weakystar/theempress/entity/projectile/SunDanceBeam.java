package com.weakystar.theempress.entity.projectile;

import com.weakystar.theempress.entity.EmpressDamage;
import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One huge light beam coming out of her, slowly turning around in its own (often tilted) plane. */
public class SunDanceBeam extends EmpressProjectile {
    public static final double LENGTH = 36.0;
    /** Widest point of the beam, matching the texture's proportions. */
    public static final double WIDTH = LENGTH * 51.0 / 398.0;
    /** Beam width along its length (0 = at her, 1 = tip), measured from the texture. */
    private static final float[] PROFILE = {0.06F, 0.49F, 0.88F, 1.0F, 0.92F, 0.84F, 0.73F, 0.49F, 0.25F, 0.0F, 0.0F};
    private static final int GROW = 8;

    private Vec3 u = new Vec3(1, 0, 0);
    private Vec3 v = new Vec3(0, 0, 1);
    private float startAngle;
    private float turnSpeed;

    public SunDanceBeam(EntityType<?> type, Level level) {
        super(type, level);
    }

    /**
     * The beam turns in the plane of u and v (unit vectors at right angles), from u towards v.
     * Angles in radians.
     */
    public void launch(Vec3 u, Vec3 v, float startAngle, float turnSpeed, int life) {
        this.u = u;
        this.v = v;
        this.startAngle = startAngle;
        this.turnSpeed = turnSpeed;
        this.life = life;
    }

    public Vec3 direction(float age) {
        float angle = startAngle + turnSpeed * age;
        return u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
    }

    /** 0..1 size while growing in and fading out. */
    public float scale(float age) {
        float in = Mth.clamp(age / GROW, 0.0F, 1.0F);
        float out = Mth.clamp((life - age) / GROW, 0.0F, 1.0F);
        return Math.min(in, out);
    }

    public static float profile(double along) {
        double f = Mth.clamp(along, 0.0, 1.0) * (PROFILE.length - 1);
        int i = Math.min((int) f, PROFILE.length - 2);
        return (float) Mth.lerp(f - i, PROFILE[i], PROFILE[i + 1]);
    }

    @Override
    protected void move(int age) {
        EmpressOfLight owner = getOwner();
        if (owner != null) {
            setPos(owner.center());
        }
    }

    @Override
    protected void hurtPlayers(EmpressOfLight owner) {
        float scale = scale(tickCount);
        if (scale < 0.6F) {
            return;
        }
        Vec3 origin = position();
        Vec3 dir = direction(tickCount);
        double length = LENGTH * scale;
        int sections = 9;
        for (ServerPlayer player : targets(owner)) {
            for (int i = 0; i < sections; i++) {
                double a = (double) i / sections;
                double b = (double) (i + 1) / sections;
                // Full drawn width, so hits match what you see.
                double radius = WIDTH * size * 0.5 * scale * profile((a + b) * 0.5);
                if (radius > 0.05 && touches(player, origin.add(dir.scale(length * a)), origin.add(dir.scale(length * b)), radius)) {
                    hit(player, owner, EmpressDamage.SUN_DANCE, owner.attackDamage(EmpressOfLight.Hit.SUN_DANCE), false);
                    break;
                }
            }
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(LENGTH);
    }

    @Override
    protected void writeExtra(RegistryFriendlyByteBuf buf) {
        writeVec(buf, u);
        writeVec(buf, v);
        buf.writeFloat(startAngle);
        buf.writeFloat(turnSpeed);
    }

    @Override
    protected void readExtra(RegistryFriendlyByteBuf buf) {
        u = readVec(buf);
        v = readVec(buf);
        startAngle = buf.readFloat();
        turnSpeed = buf.readFloat();
    }
}

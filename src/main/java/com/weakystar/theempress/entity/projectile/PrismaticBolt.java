package com.weakystar.theempress.entity.projectile;

import com.weakystar.theempress.entity.EmpressDamage;
import com.weakystar.theempress.entity.EmpressOfLight;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

/** Flies out, slows down, then homes in on its target. Tracking is loose on purpose: sharp turns dodge it. */
public class PrismaticBolt extends EmpressProjectile {
    private static final double SLOWDOWN = 0.88;
    /** Hit radius at size 1, matching the spinning streak and the crystal as drawn. */
    public static final double RADIUS = 0.4;

    private Vec3 velocity = Vec3.ZERO;
    private int homingDelay = 15;
    private int targetId = -1;
    private double homingSpeed = 0.8;
    private double turn = 0.06;

    /** Client only: recent positions for the trail. */
    public final Deque<Vec3> trail = new ArrayDeque<>();

    public PrismaticBolt(EntityType<?> type, Level level) {
        super(type, level);
    }

    /** turn is how much of the gap to the wanted velocity it closes each tick (0..1). */
    public void launch(Vec3 velocity, int homingDelay, Entity target, double homingSpeed, double turn) {
        this.homingSpeed = homingSpeed;
        this.turn = turn;
        this.velocity = velocity;
        this.homingDelay = homingDelay;
        this.targetId = target.getId();
    }

    public Vec3 getVelocity() {
        return velocity;
    }

    @Override
    protected void move(int age) {
        if (age < homingDelay) {
            velocity = velocity.scale(SLOWDOWN);
        } else if (level().getEntity(targetId) instanceof Player target && target.isAlive()) {
            Vec3 aim = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(position());
            if (aim.lengthSqr() > 1.0E-4) {
                Vec3 desired = aim.normalize().scale(homingSpeed);
                velocity = velocity.add(desired.subtract(velocity).scale(turn));
            }
        }
        setPos(position().add(velocity));
        if (level().isClientSide()) {
            trail.addFirst(position());
            while (trail.size() > 8) {
                trail.removeLast();
            }
        }
    }

    @Override
    protected void hurtPlayers(EmpressOfLight owner) {
        Vec3 from = new Vec3(xo, yo, zo);
        for (ServerPlayer player : targets(owner)) {
            if (touches(player, from, position(), RADIUS * size)
                    && hit(player, owner, EmpressDamage.PRISMATIC_BOLT, owner.attackDamage(EmpressOfLight.Hit.PRISMATIC_BOLT), true)) {
                discard();
                return;
            }
        }
    }

    @Override
    protected void writeExtra(RegistryFriendlyByteBuf buf) {
        writeVec(buf, velocity);
        buf.writeVarInt(homingDelay);
        buf.writeVarInt(targetId);
        buf.writeDouble(homingSpeed);
        buf.writeDouble(turn);
    }

    @Override
    protected void readExtra(RegistryFriendlyByteBuf buf) {
        velocity = readVec(buf);
        homingDelay = buf.readVarInt();
        targetId = buf.readVarInt();
        homingSpeed = buf.readDouble();
        turn = buf.readDouble();
    }
}

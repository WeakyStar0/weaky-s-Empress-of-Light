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
 * Appears, shows its path with a thin colored line, then flies straight along it.
 * Harmless until launched. Each lance hits a player at most once.
 */
public class EtherealLance extends EmpressProjectile {
    /** Length at size 1. The drawn lance is this long and LENGTH / 5 tall (texture is 120x24). */
    public static final double LENGTH = 4.5;
    public static final double TELEGRAPH_LENGTH = 48.0;
    /** Half the drawn height, so hits match what you see. */
    private static final double RADIUS = LENGTH / 10.0;

    private Vec3 start = Vec3.ZERO;
    private Vec3 direction = new Vec3(1, 0, 0);
    private int telegraph = 30;
    private double speed = 1.6;

    public EtherealLance(EntityType<?> type, Level level) {
        super(type, level);
    }

    /** start is the back end of the lance, direction must be normalized. */
    public void launch(Vec3 start, Vec3 direction, int telegraph, double speed, int flightTicks) {
        this.start = start;
        this.direction = direction;
        this.telegraph = telegraph;
        this.speed = speed;
        this.life = telegraph + flightTicks;
        setPos(start);
    }

    public Vec3 getHeading() {
        return direction;
    }

    public int getTelegraph() {
        return telegraph;
    }

    public boolean isLaunched(float age) {
        return age > telegraph;
    }

    @Override
    protected void move(int age) {
        setPos(start.add(direction.scale(speed * Math.max(0, age - telegraph))));
    }

    @Override
    protected void hurtPlayers(EmpressOfLight owner) {
        if (tickCount <= telegraph) {
            return;
        }
        Vec3 tail = new Vec3(xo, yo, zo);
        Vec3 tip = position().add(direction.scale(LENGTH * size));
        for (ServerPlayer player : targets(owner)) {
            if (touches(player, tail, tip, RADIUS * size)) {
                hit(player, owner, EmpressDamage.ETHEREAL_LANCE, owner.attackDamage(EmpressOfLight.Hit.ETHEREAL_LANCE), true);
            }
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // Covers the warning line too, so it doesn't vanish when the lance itself is off screen.
        Vec3 end = start.add(direction.scale(TELEGRAPH_LENGTH));
        return new AABB(start, end).minmax(getBoundingBox()).inflate(1.0);
    }

    @Override
    protected void writeExtra(RegistryFriendlyByteBuf buf) {
        writeVec(buf, start);
        writeVec(buf, direction);
        buf.writeVarInt(telegraph);
        buf.writeDouble(speed);
    }

    @Override
    protected void readExtra(RegistryFriendlyByteBuf buf) {
        start = readVec(buf);
        direction = readVec(buf);
        telegraph = buf.readVarInt();
        speed = buf.readDouble();
        setPos(start);
    }
}

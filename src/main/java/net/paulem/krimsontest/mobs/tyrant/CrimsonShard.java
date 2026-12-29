package net.paulem.krimsontest.mobs.tyrant;

import net.paulem.krimson.KrimsonPlugin;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** A shard fired from the Tyrant's halo: slightly homing, and made of particles only. */
final class CrimsonShard extends BukkitRunnable {
    private static final double SPEED = 0.95;
    private static final double TURN = 0.07;
    private static final double DAMAGE = 5.0;
    private static final int LIFETIME = 50;

    private final Mob shooter;
    private final LivingEntity target;
    private final Location position;
    private Vector direction;
    private int age;

    private CrimsonShard(Mob shooter, LivingEntity target, Location from, Vector direction) {
        this.shooter = shooter;
        this.target = target;
        this.position = from;
        this.direction = direction;
    }

    static void fire(Mob shooter, LivingEntity target, Location from) {
        Vector outwards = Vector.getRandom().subtract(new Vector(0.5, 0.2, 0.5)).normalize();
        Vector aim = target.getEyeLocation().subtract(from).toVector().normalize();
        new CrimsonShard(shooter, target, from, aim.add(outwards.multiply(0.55)).normalize())
                .runTaskTimer(KrimsonPlugin.getInstance(), 0L, 1L);
    }

    @Override
    public void run() {
        if (++age > LIFETIME || !target.getWorld().equals(position.getWorld())) {
            cancel();
            return;
        }
        Vector wanted = target.getEyeLocation().subtract(position).toVector();
        if (wanted.lengthSquared() > 1.0E-3) {
            direction = direction.multiply(1.0 - TURN).add(wanted.normalize().multiply(TURN)).normalize();
        }

        RayTraceResult hit = position.getWorld().rayTrace(position, direction, SPEED,
                FluidCollisionMode.NEVER, true, 0.35,
                entity -> entity instanceof LivingEntity && entity != shooter);
        for (int i = 0; i < 4; i++) {
            Location point = position.clone().add(direction.clone().multiply(SPEED * i / 4.0));
            TyrantEffects.glow(point, 2, 0.04, 1.5F);
        }
        TyrantEffects.spawn(Particle.CRIT, position, 2, 0.05, 0.02, null);

        if (hit != null) {
            Location point = hit.getHitPosition().toLocation(position.getWorld());
            TyrantEffects.spawn(Particle.LAVA, point, 5, 0.1, 0.0, null);
            TyrantEffects.glow(point, 24, 0.3, 2.0F);
            if (hit.getHitEntity() instanceof LivingEntity victim) {
                // Several shards land within the half second a victim is normally immune for.
                victim.setNoDamageTicks(0);
                victim.damage(DAMAGE, shooter);
            }
            cancel();
            return;
        }
        position.add(direction.clone().multiply(SPEED));
    }
}

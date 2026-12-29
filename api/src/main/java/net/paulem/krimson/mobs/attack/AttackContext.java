package net.paulem.krimson.mobs.attack;

import net.paulem.krimson.mobs.CustomMobInstance;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One use of a {@link MobAttack}: who does it, to whom, and the usual ways of hitting things. */
public final class AttackContext {
    private final CustomMobInstance mob;
    private final MobAttack attack;
    private final LivingEntity target;
    private final Set<LivingEntity> alreadyHit = new HashSet<>();

    private final List<Location> marks = new ArrayList<>();

    private boolean aiming = true;
    private double dashSpeed;

    public AttackContext(CustomMobInstance mob, MobAttack attack, LivingEntity target) {
        this.mob = mob;
        this.attack = attack;
        this.target = target;
    }

    public CustomMobInstance mob() {
        return mob;
    }

    public Mob entity() {
        return mob.entity();
    }

    public MobAttack attack() {
        return attack;
    }

    public LivingEntity target() {
        return target;
    }

    public World world() {
        return entity().getWorld();
    }

    /** Where a locator or bone of the model currently is. */
    public Location at(String locator) {
        return mob.rig().locate(locator);
    }

    /** Horizontal unit vector the mob is facing. */
    public Vector forward() {
        double yaw = Math.toRadians(entity().getBodyYaw());
        return new Vector(-Math.sin(yaw), 0.0, Math.cos(yaw));
    }

    /** Whether the mob keeps turning towards its target; true until {@link #commit()}. */
    public boolean isAiming() {
        return aiming;
    }

    /** Locks the direction of the attack: from here on, it can be dodged. */
    public void commit() {
        aiming = false;
    }

    /** Rushes straight ahead at {@code speed} blocks per tick until called again with 0. */
    public void dash(double speed) {
        this.dashSpeed = speed;
    }

    public boolean isDashing() {
        return dashSpeed > 0.0;
    }

    /** Places picked on one keyframe for a later one, e.g. a warning and then its explosion. */
    public List<Location> marks() {
        return marks;
    }

    /** Called every tick for as long as the attack's animation lasts. */
    public void tick() {
        if (isDashing()) {
            // Gravity is left alone, so that the mob follows the ground.
            entity().setVelocity(forward().multiply(dashSpeed).setY(entity().getVelocity().getY()));
        }
        attack.tick(this);
    }

    // -------------------------------------------------------------------- who gets hit

    /** Everyone within {@code radius} blocks of {@code center}. */
    public List<LivingEntity> within(Location center, double radius) {
        return center.getNearbyLivingEntities(radius, this::canHit).stream()
                .filter(victim -> victim.getBoundingBox().getCenter().distance(center.toVector())
                        <= radius + victim.getHeight() / 2.0)
                .toList();
    }

    /** Everyone in front of the mob, within {@code range} blocks and {@code degrees} of arc. */
    public List<LivingEntity> inCone(double range, double degrees) {
        Vector forward = forward();
        Location origin = entity().getLocation();
        double reach = range + entity().getWidth() / 2.0;
        return origin.getNearbyLivingEntities(reach, this::canHit).stream()
                .filter(victim -> {
                    Vector towards = victim.getLocation().subtract(origin).toVector().setY(0);
                    double distance = towards.length();
                    // Someone standing inside the mob has no meaningful direction.
                    return distance < entity().getWidth() / 2.0
                            || (distance <= reach && Math.toDegrees(towards.angle(forward)) <= degrees / 2.0);
                })
                .toList();
    }

    private boolean canHit(LivingEntity candidate) {
        return candidate != entity() && !(candidate instanceof ArmorStand)
                && candidate.isValid() && !candidate.isInvulnerable();
    }

    // -------------------------------------------------------------------- hitting them

    /**
     * Hurts each victim and throws it away from the mob.
     *
     * @param knockback horizontal speed given, in blocks per tick
     * @param lift      vertical speed given, in blocks per tick
     */
    public void damage(Collection<LivingEntity> victims, double amount, double knockback, double lift) {
        for (LivingEntity victim : victims) {
            victim.damage(amount, entity());
            Vector push = victim.getLocation().subtract(entity().getLocation()).toVector().setY(0);
            if (push.lengthSquared() < 1.0E-4) {
                push = forward();
            }
            victim.setVelocity(push.normalize().multiply(knockback).setY(lift));
        }
    }

    /** Like {@link #damage}, but each victim is only hit once per attack. For lasting hits. */
    public void damageOnce(Collection<LivingEntity> victims, double amount, double knockback, double lift) {
        damage(victims.stream().filter(alreadyHit::add).toList(), amount, knockback, lift);
    }
}

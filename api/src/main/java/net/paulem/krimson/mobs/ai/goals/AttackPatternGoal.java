package net.paulem.krimson.mobs.ai.goals;

import net.paulem.krimson.mobs.CustomMobInstance;
import net.paulem.krimson.mobs.CustomMobs;
import net.paulem.krimson.mobs.ai.GoalCategory;
import net.paulem.krimson.mobs.ai.KrimsonGoal;
import net.paulem.krimson.mobs.attack.MobAttack;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Chases the target and picks among several {@link MobAttack}s, by distance, cooldown, boss
 * phase and weight. The mob stands still while an attack's animation plays.
 */
public final class AttackPatternGoal implements KrimsonGoal {
    private static final int REPATH_TICKS = 10;
    private static final float TURN_DEGREES = 12.0F;

    private final int priority;
    private final double speed;
    private final int pauseTicks;
    private final List<MobAttack> attacks;

    private final Map<MobAttack, Integer> readyAt = new HashMap<>();
    private int tick;
    private int nextAttackAt;
    private int repathAt;

    /**
     * @param speed      movement speed multiplier while chasing
     * @param pauseTicks breathing room between the end of an attack and the next
     */
    public AttackPatternGoal(int priority, double speed, int pauseTicks, List<MobAttack> attacks) {
        this.priority = priority;
        this.speed = speed;
        this.pauseTicks = pauseTicks;
        this.attacks = List.copyOf(attacks);
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public GoalCategory category() {
        return GoalCategory.MOVEMENT;
    }

    @Override
    public boolean canUse(Mob mob) {
        LivingEntity target = mob.getTarget();
        return target != null && target.isValid() && target.getWorld().equals(mob.getWorld());
    }

    @Override
    public void tick(Mob mob, float deltaSeconds) {
        tick++;
        LivingEntity target = mob.getTarget();
        CustomMobInstance instance = CustomMobs.manager().instanceOf(mob);
        if (target == null || instance == null) {
            return;
        }

        if (instance.animation().isActing()) {
            nextAttackAt = tick + pauseTicks;
            if (instance.isAiming()) {
                instance.turnTowards(target.getLocation(), TURN_DEGREES);
            }
            return;
        }

        double distance = horizontalDistance(mob.getLocation(), target.getLocation());
        if (tick >= nextAttackAt) {
            MobAttack attack = pick(distance, instance.phase());
            if (attack != null) {
                mob.getPathfinder().stopPathfinding();
                instance.startAttack(attack, target);
                readyAt.put(attack, tick + attack.cooldownTicks());
                repathAt = tick;
                return;
            }
        }

        if (distance <= mob.getWidth()) {
            mob.getPathfinder().stopPathfinding();
            instance.turnTowards(target.getLocation(), TURN_DEGREES);
        } else if (tick >= repathAt) {
            mob.getPathfinder().moveTo(target, speed);
            repathAt = tick + REPATH_TICKS;
        }
    }

    private MobAttack pick(double distance, int phase) {
        List<MobAttack> available = attacks.stream()
                .filter(attack -> attack.fits(distance, phase) && readyAt.getOrDefault(attack, 0) <= tick)
                .toList();
        int total = available.stream().mapToInt(MobAttack::weight).sum();
        if (total <= 0) {
            return null;
        }
        int roll = ThreadLocalRandom.current().nextInt(total);
        for (MobAttack attack : available) {
            roll -= attack.weight();
            if (roll < 0) {
                return attack;
            }
        }
        return null;
    }

    private static double horizontalDistance(Location a, Location b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    @Override
    public void stop(Mob mob) {
        mob.getPathfinder().stopPathfinding();
    }
}

package net.paulem.krimson.mobs.ai.goals;

import net.paulem.krimson.mobs.ai.GoalCategory;
import net.paulem.krimson.mobs.ai.KrimsonGoal;
import net.paulem.krimson.mobs.ai.Targeting;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;

/** Bukkit-only replacement for vanilla's {@code NearestAttackableTargetGoal<Player>}. */
public final class TargetNearestPlayerGoal implements KrimsonGoal {
    private final int priority;
    private final double range;

    public TargetNearestPlayerGoal(int priority, double range) {
        this.priority = priority;
        this.range = range;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public GoalCategory category() {
        return GoalCategory.TARGET;
    }

    @Override
    public boolean canUse(Mob mob) {
        return mob.getTarget() != null || Targeting.nearestPlayer(mob, range) != null;
    }

    @Override
    public boolean canContinueToUse(Mob mob) {
        // Not necessarily a player: a mob retaliates against whatever hits it.
        LivingEntity target = mob.getTarget();
        return target != null && Targeting.isTargetable(target)
                && target.getWorld().equals(mob.getWorld())
                && target.getLocation().distanceSquared(mob.getLocation()) <= range * range;
    }

    @Override
    public void start(Mob mob) {
        if (mob.getTarget() == null) {
            mob.setTarget(Targeting.nearestPlayer(mob, range));
        }
    }

    @Override
    public void stop(Mob mob) {
        mob.setTarget(null);
    }
}

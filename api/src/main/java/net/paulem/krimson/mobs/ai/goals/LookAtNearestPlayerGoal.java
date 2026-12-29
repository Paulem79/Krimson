package net.paulem.krimson.mobs.ai.goals;

import net.paulem.krimson.mobs.ai.GoalCategory;
import net.paulem.krimson.mobs.ai.KrimsonGoal;
import net.paulem.krimson.mobs.ai.Targeting;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

/** Bukkit-only replacement for vanilla's {@code LookAtPlayerGoal}. */
public final class LookAtNearestPlayerGoal implements KrimsonGoal {
    private final int priority;
    private final double range;

    public LookAtNearestPlayerGoal(int priority, double range) {
        this.priority = priority;
        this.range = range;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public GoalCategory category() {
        return GoalCategory.LOOK;
    }

    @Override
    public boolean canUse(Mob mob) {
        return Targeting.nearestPlayer(mob, range) != null;
    }

    @Override
    public void tick(Mob mob, float deltaSeconds) {
        Player player = Targeting.nearestPlayer(mob, range);
        if (player != null) {
            mob.lookAt(player, 10.0F, 40.0F);
        }
    }
}

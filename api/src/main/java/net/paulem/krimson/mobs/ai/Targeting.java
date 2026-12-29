package net.paulem.krimson.mobs.ai;

import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** Who a mob may go after; shared by every goal that looks for someone. */
public final class Targeting {
    private Targeting() {
        /* utility class */
    }

    public static boolean isTargetable(LivingEntity entity) {
        if (!entity.isValid() || entity.isDead()) {
            return false;
        }
        return !(entity instanceof Player player)
                || (player.getGameMode() != GameMode.SPECTATOR && player.getGameMode() != GameMode.CREATIVE);
    }

    /** The closest player the mob may target within {@code range} blocks, or {@code null}. */
    @Nullable
    public static Player nearestPlayer(Mob mob, double range) {
        Player nearest = null;
        double nearestDistance = range * range;
        for (Player player : mob.getWorld().getPlayers()) {
            double distance = player.getLocation().distanceSquared(mob.getLocation());
            if (distance <= nearestDistance && isTargetable(player)) {
                nearestDistance = distance;
                nearest = player;
            }
        }
        return nearest;
    }
}

package net.paulem.krimson.mobs.listeners;

import net.paulem.krimson.mobs.CustomMobInstance;
import net.paulem.krimson.mobs.CustomMobs;
import net.paulem.krimson.mobs.ai.Targeting;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Drives the animation controller from real gameplay events, and keeps a custom mob's
 * targeting sane. Using Bukkit events (rather than overriding version-sensitive NMS
 * {@code hurt}/{@code die} method names) for the animation triggers keeps this half of the
 * system portable across Paper releases.
 */
public final class CustomMobListener implements Listener {

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent event) {
        CustomMobInstance instance = CustomMobs.manager().instanceOf(event.getEntity());
        if (instance == null) {
            return;
        }
        instance.triggerHurt();

        // Bukkit-only replacement for vanilla's HurtByTargetGoal: retaliate against whoever
        // just hit us, taking over from whatever KrimsonGoal was targeting before.
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            LivingEntity attacker = attackerOf(byEntity.getDamager());
            if (attacker != null && attacker != instance.entity() && Targeting.isTargetable(attacker)) {
                instance.entity().setTarget(attacker);
            }
        }
    }

    private static @Nullable LivingEntity attackerOf(Entity damager) {
        if (damager instanceof Projectile projectile) {
            return projectile.getShooter() instanceof LivingEntity shooter ? shooter : null;
        }
        return damager instanceof LivingEntity living ? living : null;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onDeath(EntityDeathEvent event) {
        CustomMobInstance instance = CustomMobs.manager().instanceOf(event.getEntity());
        if (instance != null) {
            instance.type().onDeath().accept(event);
            CustomMobs.manager().handleDeath(instance);
        }
    }

    /** Neither the goals nor the rig are saved with a mob: give them back when it returns. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(CustomMobs.manager()::restore);
    }

    /**
     * A custom mob's target selection is whatever {@code CustomMobType#ai} wired up via the
     * real {@code targetSelector} - this just prevents unrelated vanilla systems (e.g. a
     * zombie-reinforcement call from a nearby real zombie) from overriding that choice.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onTarget(EntityTargetEvent event) {
        if (CustomMobs.manager().isCustomMob(event.getEntity())
                && event.getReason() == EntityTargetEvent.TargetReason.REINFORCEMENT_TARGET) {
            event.setCancelled(true);
        }
    }
}

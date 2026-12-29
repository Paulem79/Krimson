package net.paulem.krimson.mobs.boss;

import net.kyori.adventure.bossbar.BossBar;
import net.paulem.krimson.mobs.CustomMobInstance;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Runtime companion of {@link BossSettings}: plays the entrance, keeps the boss bar in sync
 * with the mob's health and shown to whoever is in range, loops the theme for them, and
 * fires each phase's callback the first time health drops below its threshold.
 */
public final class BossController {
    private final CustomMobInstance mob;
    private final BossSettings settings;
    private final BossBar bar;

    /** Players in range, and how many seconds of the theme they still have to hear. */
    private final Map<UUID, Double> viewers = new HashMap<>();

    private int phase;
    private float introRemaining;
    private float introLength;

    /** @param entrance false for a boss that was already there, coming back with its chunk */
    public BossController(CustomMobInstance mob, BossSettings settings, boolean entrance) {
        this.mob = mob;
        this.settings = settings;
        this.bar = BossBar.bossBar(settings.title(), 1.0F, settings.color(), settings.overlay(), settings.flags());

        if (entrance && settings.intro() != null) {
            introLength = mob.animation().playAction(settings.intro().animation());
            introRemaining = introLength;
        }
        if (!entrance) {
            // Its past phases already left their mark on the saved entity.
            while (phase < settings.phases().size()
                    && healthFraction() < settings.phases().get(phase).healthFractionBelow()) {
                phase++;
            }
        }
        entity().setInvulnerable(isIntroPlaying());
    }

    public CustomMobInstance mob() {
        return mob;
    }

    public LivingEntity entity() {
        return mob.entity();
    }

    public BossBar bar() {
        return bar;
    }

    /** How many phases have been entered so far. */
    public int phase() {
        return phase;
    }

    /** True during the entrance, while the boss neither acts nor takes damage. */
    public boolean isIntroPlaying() {
        return introRemaining > 0.0F;
    }

    /** The players currently taking part in the fight. */
    public Collection<Player> viewers() {
        return viewers.keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    /** Called with every instruction keyframe the boss's animations pass. */
    public void onInstruction(String instruction) {
        if (isIntroPlaying() && instruction.equals(settings.intro().titleOn())) {
            settings.intro().title().play(viewers());
        }
    }

    /** Called once per mob tick by {@code CustomMobInstance}. */
    public void tick(float deltaSeconds) {
        updateViewers();
        if (isIntroPlaying()) {
            introRemaining -= deltaSeconds;
            bar.progress(Math.max(0.0F, Math.min(1.0F, 1.0F - introRemaining / introLength)));
            if (!isIntroPlaying()) {
                entity().setInvulnerable(false);
            }
            return;
        }

        bar.progress((float) healthFraction());
        updateMusic(deltaSeconds);
        while (phase < settings.phases().size()
                && healthFraction() < settings.phases().get(phase).healthFractionBelow()) {
            phase++;
            settings.phases().get(phase - 1).onEnter().accept(this);
        }
    }

    private double healthFraction() {
        AttributeInstance max = entity().getAttribute(Attribute.MAX_HEALTH);
        double maximum = max == null ? entity().getHealth() : max.getValue();
        return maximum <= 0.0 ? 0.0 : Math.max(0.0, Math.min(1.0, entity().getHealth() / maximum));
    }

    private void updateViewers() {
        Location location = entity().getLocation();
        for (UUID id : Map.copyOf(viewers).keySet()) {
            Player player = Bukkit.getPlayer(id);
            // A little slack, so the bar does not flicker for someone walking along the edge.
            if (player == null || !isInRange(player, location, settings.range() + 8.0)) {
                leave(id);
            }
        }
        for (Player player : location.getWorld().getPlayers()) {
            if (!viewers.containsKey(player.getUniqueId()) && isInRange(player, location, settings.range())) {
                viewers.put(player.getUniqueId(), 0.0);
                player.showBossBar(bar);
            }
        }
    }

    private static boolean isInRange(Player player, Location location, double range) {
        return player.getWorld().equals(location.getWorld())
                && player.getLocation().distanceSquared(location) <= range * range;
    }

    private void updateMusic(float deltaSeconds) {
        BossSettings.Music music = settings.music();
        if (music == null) {
            return;
        }
        viewers.replaceAll((id, remaining) -> {
            if (remaining > 0.0) {
                return remaining - deltaSeconds;
            }
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.hasResourcePack()) {
                // Still downloading the pack: the client would not know the sound, so wait.
                return 0.0;
            }
            music.sound().playAttached(player);
            return music.seconds();
        });
    }

    private void leave(UUID id) {
        viewers.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.hideBossBar(bar);
            if (settings.music() != null) {
                settings.music().sound().stop(player);
            }
        }
    }

    /** Call when the boss dies or is removed, to clean up for everyone watching. */
    public void dispose() {
        for (UUID id : Map.copyOf(viewers).keySet()) {
            leave(id);
        }
    }
}

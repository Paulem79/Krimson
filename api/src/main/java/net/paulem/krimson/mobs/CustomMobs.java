package net.paulem.krimson.mobs;

import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.registry.NewFrozenRegistry;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Mob;

/**
 * Registry of every {@link CustomMobType}, and the entry point for spawning them.
 *
 * <pre>{@code
 * public static final CustomMobType<Horse> GIRAFFE = CustomMobs.register("giraffe",
 *     key -> CustomMobType.builder(key, Horse.class)
 *         .model(new NamespacedKey("myplugin", "giraffe"))
 *         .attribute(Attribute.MAX_HEALTH, 20.0).attribute(Attribute.MOVEMENT_SPEED, 0.28)
 *         .ai(() -> List.of(
 *             new FloatGoal(0),
 *             new WanderGoal(1, 1.0)))
 *         .build());
 *
 * CustomMobs.spawn(GIRAFFE, player.getLocation());
 * }</pre>
 */
public final class CustomMobs {
    private CustomMobs() {
        /* utility class */
    }

    public static final NewFrozenRegistry<CustomMobType<?>, NamespacedKey> REGISTRY = new NewFrozenRegistry<>();

    /** Lazily created on first use; started/stopped by {@code KrimsonAPI}. */
    static CustomMobManager MANAGER;

    public static void init() {
        if (MANAGER == null) {
            MANAGER = new CustomMobManager(KrimsonPlugin.getInstance());
            MANAGER.start();
        }
    }

    public static void shutdown() {
        if (MANAGER != null) {
            MANAGER.stop();
            MANAGER = null;
        }
    }

    public static <T extends Mob> CustomMobType<T> register(String key,
            java.util.function.Function<NamespacedKey, CustomMobType<T>> factory) {
        NamespacedKey identifier = new NamespacedKey(KrimsonPlugin.getInstance(), key);
        CustomMobType<T> type = factory.apply(identifier);
        warnAboutMissingAnimations(type);
        REGISTRY.register(type);
        KrimsonPlugin.getInstance().getLogger().info("Registered custom mob: " + identifier.getKey());
        return type;
    }

    /** Better told at startup than discovered as a mob frozen in place. */
    private static void warnAboutMissingAnimations(CustomMobType<?> type) {
        type.animations().forEach((state, animation) -> {
            if (type.findAnimation(state) == null) {
                KrimsonPlugin.getInstance().getLogger().warning(type.getKey() + ": no animation \""
                        + animation + "\" for state \"" + state + "\" in model " + type.modelKey()
                        + ". It has: " + String.join(", ", type.model().getModel().animations.keySet()));
            }
        });
    }

    public static <T extends Mob> CustomMobInstance spawn(CustomMobType<T> type, Location location) {
        return MANAGER.spawn(type, location);
    }

    public static CustomMobManager manager() {
        return MANAGER;
    }
}

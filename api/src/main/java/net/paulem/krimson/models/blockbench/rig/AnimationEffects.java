package net.paulem.krimson.models.blockbench.rig;

import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.models.blockbench.anim.AnimationEvent;
import net.paulem.krimson.sounds.CustomSound;
import net.paulem.krimson.sounds.Sounds;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.SoundCategory;
import org.bukkit.block.data.BlockData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Turns the sound and particle keyframes of a Blockbench animation into the real thing.
 *
 * <p><b>Sounds.</b> The keyframe's effect name is a key registered in {@link Sounds}, in the
 * model's own namespace unless it has one ({@code "tyrant_roar"}), or any vanilla sound
 * ({@code "minecraft:entity.generic.explode"}).
 *
 * <p><b>Particles.</b> The effect name is a vanilla particle ({@code "flame"}), emitted at the
 * keyframe's locator. Its script field takes optional settings, separated by spaces:
 * {@code count=20 spread=0.5 speed=0.1}, plus {@code color=#b01020 size=1.5} for {@code dust}
 * and {@code block=stone} for {@code block}.
 */
final class AnimationEffects {
    private static final Set<String> REPORTED = new HashSet<>();

    private AnimationEffects() {
        /* utility class */
    }

    static void play(AnimationEvent event, ModelInstance rig) {
        try {
            if (event.type() == AnimationEvent.Type.SOUND) {
                playSound(event, rig);
            } else {
                spawnParticle(event, rig);
            }
        } catch (IllegalArgumentException exception) {
            // A typo in a model must not stop the mob wearing it: say so once and carry on.
            if (REPORTED.add(rig.model().parent.getKey() + event.value() + event.script())) {
                KrimsonPlugin.getInstance().getLogger().warning(rig.model().parent.getKey()
                        + ": effect \"" + event.value() + "\" ignored: " + exception.getMessage());
            }
        }
    }

    private static void playSound(AnimationEvent event, ModelInstance rig) {
        String name = event.value();
        boolean namespaced = name.contains(":");
        NamespacedKey key = namespaced ? NamespacedKey.fromString(name)
                : new NamespacedKey(rig.model().parent.getKey().getNamespace(), name.toLowerCase(Locale.ROOT));
        if (key == null) {
            throw new IllegalArgumentException("not a valid sound key");
        }
        Location location = rig.locate(event.locator());
        CustomSound sound = Sounds.REGISTRY.getOrNull(key);
        if (sound != null) {
            sound.play(location);
        } else if (namespaced) {
            location.getWorld().playSound(location, name, SoundCategory.HOSTILE, 1.5F, 1.0F);
        } else {
            throw new IllegalArgumentException("no sound registered as " + key);
        }
    }

    private static void spawnParticle(AnimationEvent event, ModelInstance rig) {
        NamespacedKey key = NamespacedKey.fromString(event.value().toLowerCase(Locale.ROOT));
        Particle particle = key == null ? null : Registry.PARTICLE_TYPE.get(key);
        if (particle == null) {
            throw new IllegalArgumentException("unknown particle");
        }

        Map<String, String> settings = new HashMap<>();
        for (String setting : event.script().trim().split("[\\s;]+")) {
            int equals = setting.indexOf('=');
            if (equals > 0) {
                settings.put(setting.substring(0, equals), setting.substring(equals + 1));
            }
        }

        Object data = null;
        if (particle.getDataType() == Particle.DustOptions.class) {
            int rgb = Integer.parseInt(settings.getOrDefault("color", "#ffffff").replace("#", ""), 16);
            data = new Particle.DustOptions(Color.fromRGB(rgb), number(settings, "size", 1.0));
        } else if (particle.getDataType() == BlockData.class) {
            data = Bukkit.createBlockData(settings.getOrDefault("block", "stone"));
        } else if (particle.getDataType() != Void.class) {
            throw new IllegalArgumentException("this particle needs settings a keyframe cannot give; "
                    + "use an instruction keyframe and spawn it from code");
        }

        float spread = number(settings, "spread", 0.2) * rig.scale();
        Location location = rig.locate(event.locator());
        location.getWorld().spawnParticle(particle, location, (int) number(settings, "count", 10),
                spread, spread, spread, number(settings, "speed", 0.02), data, true);
    }

    private static float number(Map<String, String> settings, String name, double fallback) {
        String raw = settings.get(name);
        return raw == null ? (float) fallback : Float.parseFloat(raw);
    }
}

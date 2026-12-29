package net.paulem.krimson.sounds;

import lombok.Getter;
import net.paulem.krimson.models.bdengine.BDEngineModel;
import net.paulem.krimson.registry.RegistryKey;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Represents a custom sound registered through the Krimson API.
 * Follows the same pattern as {@link net.paulem.krimson.items.CustomItem}
 * and {@link BDEngineModel}.
 *
 * <p>The sound file (.ogg) should be placed in the plugin's resources at
 * {@code assets/krimson/sounds/<key>.ogg} and will be automatically
 * included in the generated resource pack.</p>
 */
public class CustomSound implements RegistryKey<NamespacedKey> {
    @Getter
    private final NamespacedKey key;
    /**
     * -- GETTER --
     *  Gets the Minecraft sound category (record, master, music, weather, blocks, etc.).
     */
    @Getter
    private final SoundCategory soundCategory;
    /**
     * -- GETTER --
     *  Whether this sound should be streamed (true for long audio like music).
     */
    @Getter
    private final boolean stream;
    /**
     * -- GETTER --
     *  Gets the default volume (0.0–1.0).
     */
    @Getter
    private final float volume;
    /**
     * -- GETTER --
     *  Gets the default pitch (0.5–2.0).
     */
    @Getter
    private final float pitch;

    /**
     * -- GETTER --
     *  How many recordings to pick from at random: with 3, the files are
     *  {@code <key>_1.ogg} to {@code <key>_3.ogg} instead of {@code <key>.ogg}.
     */
    @Getter
    private final int variants;

    public CustomSound(NamespacedKey key) {
        this(key, SoundCategory.RECORDS, true, 1.0f, 1.0f);
    }

    public CustomSound(NamespacedKey key, SoundCategory soundCategory, boolean stream, float volume, float pitch) {
        this(key, soundCategory, stream, volume, pitch, 1);
    }

    /**
     * @param volume above 1, the sound is no louder but carries further: 16 blocks per unit
     */
    public CustomSound(NamespacedKey key, SoundCategory soundCategory, boolean stream, float volume, float pitch,
                       int variants) {
        this.variants = variants;
        this.key = key;
        this.soundCategory = soundCategory;
        this.stream = stream;
        this.volume = volume;
        this.pitch = pitch;
    }

    /**
     * Gets the resource pack namespace and key for the sound event.
     *
     * @return "namespace:key" format, e.g. "krimson:test_sound"
     */
    public String getSoundKey() {
        return key.getNamespace() + ":" + key.getKey();
    }

    /** Names of the .ogg files, without extension, in {@code assets/<namespace>/sounds/}. */
    public List<String> getFileNames() {
        if (variants <= 1) {
            return List.of(key.getKey());
        }
        return IntStream.rangeClosed(1, variants).mapToObj(variant -> key.getKey() + "_" + variant).toList();
    }

    /** Plays the sound at a place, with its default volume and pitch. */
    public void play(Location location) {
        play(location, volume, pitch);
    }

    /** Plays the sound to one player, following them around: for music. */
    public void playAttached(Player player) {
        player.playSound(player, getSoundKey(), soundCategory, volume, pitch);
    }

    public void stop(Player player) {
        player.stopSound(getSoundKey(), soundCategory);
    }

    public void play(Player player, float volume, float pitch) {
        player.playSound(player.getLocation(), getSoundKey(), soundCategory, volume, pitch);
    }

    public void play(Location location, float volume, float pitch) {
        location.getWorld().playSound(location, getSoundKey(), soundCategory, volume, pitch);
    }
}

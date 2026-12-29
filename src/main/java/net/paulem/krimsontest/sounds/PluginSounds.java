package net.paulem.krimsontest.sounds;

import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.sounds.CustomSound;
import net.paulem.krimson.sounds.Sounds;
import org.bukkit.SoundCategory;

/**
 * Test plugin sounds — mirrors the pattern of
 * {@link net.paulem.krimsontest.blocks.PluginBlocks},
 * {@link net.paulem.krimsontest.items.PluginItems}, and
 * {@link net.paulem.krimsontest.models.PluginModels}.
 */
public class PluginSounds {
    private PluginSounds() {
        /* This utility class should not be instantiated */
    }

    public static final CustomSound TEST_SOUND = Sounds.registerSound("test_sound", CustomSound::new);
    public static final CustomSound SUMMON_STAND = Sounds.registerSound("summon_stand", CustomSound::new);
    public static final CustomSound SUMMON_KILLER_QUEEN = Sounds.registerSound("summon_killer_queen", CustomSound::new);
    public static final CustomSound STAND_THEWORLD_MUDA2 = Sounds.registerSound("stand_theworld_muda2", CustomSound::new);
    public static final CustomSound STAND_THEWORLD_MUDA3 = Sounds.registerSound("stand_theworld_muda3", CustomSound::new);
    public static final CustomSound THEWORLD_MUDA = Sounds.registerSound("the_world_muda", CustomSound::new);

    // The Crimson Tyrant's. Most are played by its animations, by name.
    public static final CustomSound TYRANT_ROAR = tyrantSound("tyrant_roar", 5.0F, 1);
    public static final CustomSound TYRANT_GROWL = tyrantSound("tyrant_growl", 2.5F, 3);
    public static final CustomSound TYRANT_HURT = tyrantSound("tyrant_hurt", 1.5F, 3);
    public static final CustomSound TYRANT_DEATH = tyrantSound("tyrant_death", 5.0F, 1);
    public static final CustomSound TYRANT_SLASH = tyrantSound("tyrant_slash", 2.0F, 2);
    public static final CustomSound TYRANT_SLAM = tyrantSound("tyrant_slam", 3.5F, 1);
    public static final CustomSound TYRANT_STEP = tyrantSound("tyrant_step", 1.5F, 3);
    public static final CustomSound TYRANT_ERUPT = tyrantSound("tyrant_erupt", 3.5F, 1);
    public static final CustomSound TYRANT_CRYSTAL = tyrantSound("tyrant_crystal", 3.0F, 1);
    public static final CustomSound TYRANT_LETTER = tyrantSound("tyrant_letter", 0.7F, 1);

    /** Long enough to be worth streaming from disk rather than loading whole. */
    public static final CustomSound TYRANT_THEME = Sounds.registerSound("tyrant_theme",
            key -> new CustomSound(key, SoundCategory.RECORDS, true, 0.6F, 1.0F));

    private static CustomSound tyrantSound(String name, float volume, int variants) {
        return Sounds.registerSound(name,
                key -> new CustomSound(key, SoundCategory.HOSTILE, false, volume, 1.0F, variants));
    }

    public static void init() {
        KrimsonPlugin.getInstance().getLogger().info("Registering sounds...");
        Sounds.REGISTRY.freeze();
    }
}

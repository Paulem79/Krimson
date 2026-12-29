package net.paulem.krimson.ui.font;

import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.registry.NewFrozenRegistry;
import org.bukkit.NamespacedKey;

import java.util.function.Function;

/**
 * Registry of every {@link BitmapFont}, mirroring {@link net.paulem.krimson.sounds.Sounds}.
 *
 * <pre>{@code
 * public static final BitmapFont RUNES = Fonts.register("runes",
 *     key -> BitmapFont.builder(key).sheet("runes", 16, 12, "ABCDEFGH", "IJKLMNOP").build());
 * }</pre>
 */
public final class Fonts {
    public static final NewFrozenRegistry<BitmapFont, NamespacedKey> REGISTRY = new NewFrozenRegistry<>();

    private Fonts() {
        /* utility class */
    }

    public static BitmapFont register(String key, Function<NamespacedKey, BitmapFont> factory) {
        BitmapFont font = factory.apply(new NamespacedKey(KrimsonPlugin.getInstance(), key));
        REGISTRY.register(font);
        KrimsonPlugin.getInstance().getLogger().info("Registered font: " + key);
        return font;
    }
}

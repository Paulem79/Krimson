package net.paulem.krimsontest.fonts;

import net.kyori.adventure.text.Component;
import net.paulem.krimson.ui.font.BitmapFont;
import net.paulem.krimson.ui.font.Fonts;

/** Test plugin fonts: hand-drawn letters, and the frame that goes around a boss bar. */
public final class PluginFonts {
    /** Everything in {@code boss_letters.png}, row by row. */
    private static final String[] LETTERS = {
            "ABCDEFGHIJ",
            "KLMNOPQRST",
            "UVWXYZ!?'-",
            "0123456789",
            "ÉÈÊÀÂÎÔÛÙÇ",
            "ËÏ.,\0\0\0\0\0\0"
    };

    private static final String FRAME = "\uE100";

    /** Titles are drawn four times bigger than other text, hence the small height. */
    public static final BitmapFont BOSS_TITLE = Fonts.register("boss_title",
            key -> BitmapFont.builder(key).sheet("boss_letters", 8, 7, LETTERS).build());

    /** The same letters at boss bar size, and an ornate frame that fits around the bar. */
    public static final BitmapFont BOSS_BAR = Fonts.register("boss_bar",
            key -> BitmapFont.builder(key)
                    .sheet("boss_letters", 12, 12, LETTERS)
                    .sheet("boss_frame", 27, 13, FRAME)
                    .build());

    private PluginFonts() {
        /* utility class */
    }

    /** A boss bar title: the name, over a frame drawn around the bar itself. */
    public static Component framedBossName(String name) {
        return BOSS_BAR.centered(FRAME, name);
    }

    public static void init() {
        Fonts.REGISTRY.freeze();
    }
}

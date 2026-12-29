package net.paulem.krimson.ui.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.paulem.krimson.ui.font.BitmapFont;

/**
 * Draws images in a chest GUI, by laying out the glyphs of a {@link BitmapFont} in its title.
 *
 * <p>Coordinates are GUI pixels from the top left corner of the vanilla window. A glyph's column is chosen
 * when drawing it, but its row is part of the font: give its sheet an ascent of {@link #ascent(int)}.
 * Later glyphs cover earlier ones, and items are always drawn above.
 */
public final class GuiCanvas {
    /** Where the client starts writing the title, and the row of its baseline. */
    private static final int TITLE_X = 8;
    private static final int BASELINE_Y = 13;

    private final BitmapFont font;
    private final TextComponent.Builder out = Component.text();
    private int cursor = TITLE_X;

    public GuiCanvas(BitmapFont font) {
        this.font = font;
    }

    /** The ascent of a font sheet whose top must be {@code y} pixels below the top of the window. */
    public static int ascent(int y) {
        return BASELINE_Y - y;
    }

    public GuiCanvas draw(int x, char glyph) {
        String text = String.valueOf(glyph);
        moveTo(x);
        out.append(font.text(text));
        cursor += font.width(text);
        return this;
    }

    /** Ends with the actual title, in its usual place. */
    public Component title(Component title) {
        moveTo(TITLE_X);
        return out.append(title).build();
    }

    private void moveTo(int x) {
        if (x != cursor) {
            out.append(font.space(x - cursor));
            cursor = x;
        }
    }
}

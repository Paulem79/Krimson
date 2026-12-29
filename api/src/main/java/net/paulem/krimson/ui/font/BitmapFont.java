package net.paulem.krimson.ui.font;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.paulem.krimson.KrimsonPlugin;
import net.paulem.krimson.registry.RegistryKey;
import org.bukkit.NamespacedKey;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A font drawn as an image: hand-made letters, icons, frames... Its sheets are PNG files in
 * {@code assets/<namespace>/textures/font/}, each a grid of equally sized cells, and are added
 * to the generated resource pack on their own.
 *
 * <p>Knows the width of its glyphs, as the client computes it, so text can be measured, laid
 * out with {@link #space(int)} and centred.
 */
public final class BitmapFont implements RegistryKey<NamespacedKey> {
    /** First of the private-use characters standing for a shift of +1, +2, +4... pixels. */
    private static final char POSITIVE_SPACES = '\uE000';
    private static final char NEGATIVE_SPACES = '\uE010';
    private static final int SPACE_POWERS = 10;

    private final NamespacedKey key;
    private final List<Sheet> sheets;
    private final int spaceWidth;
    private final Map<Character, Integer> widths = new HashMap<>();

    /**
     * One image of the font.
     *
     * @param texture file name in {@code textures/font/}, without its extension
     * @param height  height glyphs are drawn at, in GUI pixels; the image may be more detailed
     * @param ascent  how far the glyphs' top is above the text's baseline
     * @param rows    the character each cell stands for, one string per row
     */
    public record Sheet(String texture, int height, int ascent, List<String> rows) {
    }

    private BitmapFont(Builder builder) {
        this.key = builder.key;
        this.sheets = List.copyOf(builder.sheets);
        this.spaceWidth = builder.spaceWidth;
        this.sheets.forEach(this::measure);
    }

    public static Builder builder(NamespacedKey key) {
        return new Builder(key);
    }

    @Override
    public NamespacedKey getKey() {
        return key;
    }

    public List<Sheet> sheets() {
        return sheets;
    }

    /** Path of a sheet's image among the plugin's resources. */
    public String resourcePath(Sheet sheet) {
        return "assets/" + key.getNamespace() + "/textures/font/" + sheet.texture() + ".png";
    }

    /** Every character that only moves the cursor, and by how much. */
    public Map<Character, Integer> advances() {
        Map<Character, Integer> advances = new HashMap<>();
        advances.put(' ', spaceWidth);
        for (int power = 0; power < SPACE_POWERS; power++) {
            advances.put((char) (POSITIVE_SPACES + power), 1 << power);
            advances.put((char) (NEGATIVE_SPACES + power), -(1 << power));
        }
        return advances;
    }

    // ---------------------------------------------------------------------- text

    /** {@code text} in this font, in the image's own colours. */
    public Component text(String text) {
        return Component.text(toGlyphs(text), NamedTextColor.WHITE)
                .shadowColor(ShadowColor.none())
                .font(Key.key(key.getNamespace(), key.getKey()));
    }

    /** An invisible gap; negative values move back over what was already drawn. */
    public Component space(int pixels) {
        return text(spaceString(pixels));
    }

    /** Width of {@code text} in GUI pixels, spacing included. */
    public int width(String text) {
        Map<Character, Integer> advances = advances();
        int width = 0;
        for (char character : toGlyphs(text).toCharArray()) {
            width += advances.getOrDefault(character, widths.getOrDefault(character, 0));
        }
        return width;
    }

    /** Draws {@code over} centred on top of {@code under}, both in this font, as wide as {@code under}. */
    public Component centered(String under, String over) {
        int left = (width(under) - width(over)) / 2;
        String layout = under + spaceString(-width(under) + left) + over
                + spaceString(width(under) - left - width(over));
        return text(layout);
    }

    private static String spaceString(int pixels) {
        StringBuilder out = new StringBuilder();
        char first = pixels < 0 ? NEGATIVE_SPACES : POSITIVE_SPACES;
        int rest = Math.min(Math.abs(pixels), (1 << SPACE_POWERS) - 1);
        for (int power = SPACE_POWERS - 1; power >= 0; power--) {
            if ((rest & (1 << power)) != 0) {
                out.append((char) (first + power));
            }
        }
        return out.toString();
    }

    /** Fonts often only have capitals: falls back to them for a missing lowercase letter. */
    private String toGlyphs(String text) {
        StringBuilder out = new StringBuilder();
        for (char character : text.toCharArray()) {
            out.append(widths.containsKey(character) ? character : Character.toUpperCase(character));
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ measuring

    private void measure(Sheet sheet) {
        BufferedImage image;
        try (InputStream stream = KrimsonPlugin.getInstance().getResource(resourcePath(sheet))) {
            image = stream == null ? null : ImageIO.read(stream);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Unreadable font sheet " + resourcePath(sheet), exception);
        }
        if (image == null) {
            throw new IllegalArgumentException("Missing font sheet " + resourcePath(sheet));
        }

        int cellWidth = image.getWidth() / sheet.rows().get(0).length();
        int cellHeight = image.getHeight() / sheet.rows().size();
        float scale = (float) sheet.height() / cellHeight;
        for (int row = 0; row < sheet.rows().size(); row++) {
            String characters = sheet.rows().get(row);
            for (int column = 0; column < characters.length(); column++) {
                int used = usedWidth(image, column * cellWidth, row * cellHeight, cellWidth, cellHeight);
                widths.put(characters.charAt(column), (int) (0.5 + used * scale) + 1);
            }
        }
        // Holds a cell's place in a row without being a glyph.
        widths.remove('\u0000');
    }

    private static int usedWidth(BufferedImage image, int left, int top, int width, int height) {
        for (int x = width - 1; x >= 0; x--) {
            for (int y = 0; y < height; y++) {
                if ((image.getRGB(left + x, top + y) >>> 24) != 0) {
                    return x + 1;
                }
            }
        }
        return 0;
    }

    public static final class Builder {
        private final NamespacedKey key;
        private final List<Sheet> sheets = new ArrayList<>();
        private int spaceWidth = 4;

        private Builder(NamespacedKey key) {
            this.key = key;
        }

        /**
         * Adds an image. Every row must have as many characters; use {@code \u0000} for an
         * empty cell.
         */
        public Builder sheet(String texture, int height, int ascent, String... rows) {
            this.sheets.add(new Sheet(texture, height, ascent, List.of(rows)));
            return this;
        }

        /** Width of the space character, in GUI pixels. */
        public Builder spaceWidth(int pixels) {
            this.spaceWidth = pixels;
            return this;
        }

        public BitmapFont build() {
            return new BitmapFont(this);
        }
    }
}

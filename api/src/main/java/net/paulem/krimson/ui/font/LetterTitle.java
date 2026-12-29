package net.paulem.krimson.ui.font;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.paulem.krimson.KrimsonPlugin;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** A title written on screen one letter at a time, in a {@link BitmapFont}. */
public final class LetterTitle {
    private static final int TICK_MILLIS = 50;

    private final BitmapFont font;
    private final String text;
    private final Component subtitle;
    private final int ticksPerLetter;
    private final int holdTicks;
    private final int fadeOutTicks;
    private final Consumer<Player> onLetter;

    private LetterTitle(Builder builder) {
        this.font = builder.font;
        this.text = builder.text;
        this.subtitle = builder.subtitle;
        this.ticksPerLetter = builder.ticksPerLetter;
        this.holdTicks = builder.holdTicks;
        this.fadeOutTicks = builder.fadeOutTicks;
        this.onLetter = builder.onLetter;
    }

    public static Builder builder(BitmapFont font, String text) {
        return new Builder(font, text);
    }

    public void play(Collection<? extends Player> viewers) {
        List<Player> players = List.copyOf(viewers);
        new BukkitRunnable() {
            private int shown;

            @Override
            public void run() {
                // Spaces are not worth a beat of their own.
                do {
                    shown++;
                } while (shown < text.length() && text.charAt(shown - 1) == ' ');

                boolean complete = shown >= text.length();
                Title title = Title.title(frame(shown), complete ? subtitle : Component.empty(),
                        Title.Times.times(Duration.ZERO,
                                ticks(complete ? holdTicks : ticksPerLetter + 20),
                                ticks(complete ? fadeOutTicks : 0)));
                for (Player player : players) {
                    if (player.isOnline()) {
                        player.showTitle(title);
                        onLetter.accept(player);
                    }
                }
                if (complete) {
                    cancel();
                }
            }
        }.runTaskTimer(KrimsonPlugin.getInstance(), 0L, ticksPerLetter);
    }

    /** The first letters, then a gap as wide as the others so that nothing ever shifts. */
    private Component frame(int letters) {
        return font.text(text.substring(0, letters)).append(font.space(font.width(text.substring(letters))));
    }

    private static Duration ticks(int ticks) {
        return Duration.ofMillis((long) ticks * TICK_MILLIS);
    }

    public static final class Builder {
        private final BitmapFont font;
        private final String text;
        private Component subtitle = Component.empty();
        private int ticksPerLetter = 2;
        private int holdTicks = 40;
        private int fadeOutTicks = 15;
        private Consumer<Player> onLetter = player -> { };

        private Builder(BitmapFont font, String text) {
            this.font = font;
            this.text = text;
        }

        /** Shown underneath once the last letter is written. */
        public Builder subtitle(Component subtitle) {
            this.subtitle = subtitle;
            return this;
        }

        public Builder ticksPerLetter(int ticks) {
            this.ticksPerLetter = ticks;
            return this;
        }

        /** How long the complete title stays, then how long it takes to fade. */
        public Builder hold(int ticks, int fadeOutTicks) {
            this.holdTicks = ticks;
            this.fadeOutTicks = fadeOutTicks;
            return this;
        }

        /** Runs for each viewer as each letter lands, e.g. to play a sound. */
        public Builder onLetter(Consumer<Player> action) {
            this.onLetter = action;
            return this;
        }

        public LetterTitle build() {
            return new LetterTitle(this);
        }
    }
}

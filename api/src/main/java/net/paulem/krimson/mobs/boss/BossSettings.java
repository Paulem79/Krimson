package net.paulem.krimson.mobs.boss;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.paulem.krimson.sounds.CustomSound;
import net.paulem.krimson.ui.font.LetterTitle;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Optional boss behaviour attached to a {@code CustomMobType}: a boss bar tracking its
 * health, an entrance, a theme, and health-percentage "phases" that can buff it, unlock
 * attacks, summon adds, etc. An ordinary mob simply won't have one of these.
 */
public final class BossSettings {
    private final Component title;
    private final BossBar.Color color;
    private final BossBar.Overlay overlay;
    private final Set<BossBar.Flag> flags;
    private final double range;
    @Nullable
    private final Intro intro;
    @Nullable
    private final Music music;
    private final List<Phase> phases;

    private BossSettings(Builder builder) {
        this.title = builder.title;
        this.color = builder.color;
        this.overlay = builder.overlay;
        this.flags = Set.copyOf(builder.flags);
        this.range = builder.range;
        this.intro = builder.intro;
        this.music = builder.music;
        this.phases = List.copyOf(builder.phases);
    }

    public static Builder builder(Component title) {
        return new Builder(title);
    }

    public Component title() {
        return title;
    }

    public BossBar.Color color() {
        return color;
    }

    public BossBar.Overlay overlay() {
        return overlay;
    }

    public Set<BossBar.Flag> flags() {
        return flags;
    }

    /** How far away, in blocks, players take part: they see the bar and hear the theme. */
    public double range() {
        return range;
    }

    @Nullable
    public Intro intro() {
        return intro;
    }

    @Nullable
    public Music music() {
        return music;
    }

    public List<Phase> phases() {
        return phases;
    }

    /**
     * The entrance: while its animation plays, the boss can neither act nor be hurt.
     *
     * @param animation  the animation to play
     * @param title      written on the screen of everyone in range
     * @param titleOn    the animation's instruction keyframe that starts the title
     */
    public record Intro(String animation, LetterTitle title, String titleOn) {
    }

    /** A theme looped for the length of the fight; {@code seconds} is the length of the file. */
    public record Music(CustomSound sound, double seconds) {
    }

    /** A health-percentage threshold ([0,1]) and what to do once the boss drops below it. */
    public record Phase(double healthFractionBelow, Consumer<BossController> onEnter) {
    }

    public static final class Builder {
        private final Component title;
        private BossBar.Color color = BossBar.Color.RED;
        private BossBar.Overlay overlay = BossBar.Overlay.PROGRESS;
        private final Set<BossBar.Flag> flags = EnumSet.noneOf(BossBar.Flag.class);
        private double range = 64.0;
        @Nullable
        private Intro intro;
        @Nullable
        private Music music;
        private final List<Phase> phases = new ArrayList<>();

        private Builder(Component title) {
            this.title = title;
        }

        public Builder color(BossBar.Color color) {
            this.color = color;
            return this;
        }

        public Builder overlay(BossBar.Overlay overlay) {
            this.overlay = overlay;
            return this;
        }

        /** Darkens the sky or brings fog to everyone who sees the bar. */
        public Builder flags(BossBar.Flag... flags) {
            this.flags.addAll(List.of(flags));
            return this;
        }

        public Builder range(double blocks) {
            this.range = blocks;
            return this;
        }

        public Builder intro(String animation, LetterTitle title, String titleOn) {
            this.intro = new Intro(animation, title, titleOn);
            return this;
        }

        public Builder music(CustomSound sound, double seconds) {
            this.music = new Music(sound, seconds);
            return this;
        }

        /** Phases are entered in the order added; add them from highest health to lowest. */
        public Builder phase(double healthFractionBelow, Consumer<BossController> onEnter) {
            this.phases.add(new Phase(healthFractionBelow, onEnter));
            return this;
        }

        public BossSettings build() {
            return new BossSettings(this);
        }
    }
}

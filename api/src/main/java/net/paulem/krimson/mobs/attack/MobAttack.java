package net.paulem.krimson.mobs.attack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One move in a mob's repertoire: which Blockbench animation it plays, when it may be picked,
 * and what happens on that animation's instruction keyframes.
 *
 * <p>The timing lives entirely in Blockbench. Put an instruction such as {@code hit} on the
 * frame where the sword connects, then say what it does:
 * <pre>{@code
 * MobAttack.builder("slash")
 *     .range(0, 5).cooldown(40)
 *     .on("hit", attack -> attack.damage(attack.inCone(5, 120), 10, 0.8, 0.2))
 *     .build();
 * }</pre>
 * Retiming the animation then never needs a change in code.
 */
public final class MobAttack {
    private final String animation;
    private final double minRange;
    private final double maxRange;
    private final int cooldownTicks;
    private final int weight;
    private final int fromPhase;
    private final Map<String, Consumer<AttackContext>> events;
    private final Consumer<AttackContext> onTick;

    private MobAttack(Builder builder) {
        this.animation = builder.animation;
        this.minRange = builder.minRange;
        this.maxRange = builder.maxRange;
        this.cooldownTicks = builder.cooldownTicks;
        this.weight = builder.weight;
        this.fromPhase = builder.fromPhase;
        this.events = Map.copyOf(builder.events);
        this.onTick = builder.onTick;
    }

    /** @param animation a state declared by the mob type, or an animation name in its bbmodel */
    public static Builder builder(String animation) {
        return new Builder(animation);
    }

    public String animation() {
        return animation;
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    public int weight() {
        return weight;
    }

    /** Whether this attack makes sense at that distance and boss phase. */
    public boolean fits(double distance, int phase) {
        return distance >= minRange && distance <= maxRange && phase >= fromPhase;
    }

    /** Runs whatever is attached to an instruction keyframe; unknown names are ignored. */
    public void fire(String instruction, AttackContext context) {
        Consumer<AttackContext> action = events.get(instruction);
        if (action != null) {
            action.accept(context);
        }
    }

    public void tick(AttackContext context) {
        onTick.accept(context);
    }

    public static final class Builder {
        private final String animation;
        private double minRange = 0.0;
        private double maxRange = 3.0;
        private int cooldownTicks = 40;
        private int weight = 1;
        private int fromPhase = 0;
        private final Map<String, Consumer<AttackContext>> events = new HashMap<>();
        private Consumer<AttackContext> onTick = context -> { };

        private Builder(String animation) {
            this.animation = animation;
        }

        /** Horizontal distance to the target, in blocks, within which the attack is used. */
        public Builder range(double min, double max) {
            this.minRange = min;
            this.maxRange = max;
            return this;
        }

        public Builder cooldown(int ticks) {
            this.cooldownTicks = ticks;
            return this;
        }

        /** How likely this attack is compared to the others available; 1 by default. */
        public Builder weight(int weight) {
            this.weight = weight;
            return this;
        }

        /** Keeps the attack for later in a boss fight: 1 is after the first phase change. */
        public Builder fromPhase(int phase) {
            this.fromPhase = phase;
            return this;
        }

        /** What an instruction keyframe named {@code instruction} does. */
        public Builder on(String instruction, Consumer<AttackContext> action) {
            this.events.put(instruction, action);
            return this;
        }

        /** Runs every tick of the attack, for anything continuous such as a dash. */
        public Builder onTick(Consumer<AttackContext> action) {
            this.onTick = action;
            return this;
        }

        public MobAttack build() {
            return new MobAttack(this);
        }
    }
}

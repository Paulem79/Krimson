package net.paulem.krimson.mobs.animation;

/**
 * The states {@link MobAnimationController} arbitrates between every tick, highest priority
 * first. Taking damage is not one of them: the hurt animation is played <em>on top</em> of
 * the current state, so hitting a mob never cancels what it is doing.
 */
public enum MobAnimState {
    /** Plays once, then the rig is torn down; never interrupted. */
    DEATH,
    /** An attack, a roar, anything triggered explicitly; plays to its end, then falls back. */
    ACTION,
    /** The mob is actually moving. */
    WALK,
    /** Standing still. The default/fallback state. */
    IDLE
}

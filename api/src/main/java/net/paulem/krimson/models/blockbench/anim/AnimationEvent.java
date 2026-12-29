package net.paulem.krimson.models.blockbench.anim;

/**
 * One keyframe of an animation's "Effects" track: something that happens at a point in time
 * rather than a pose. Authored directly in Blockbench's timeline, so a roar, the dust under a
 * footstep or the exact frame a sword connects live next to the keyframes they belong to.
 *
 * @param time    when it fires, in seconds from the start of the animation
 * @param type    which Blockbench effect channel it came from
 * @param value   the sound key, the particle name, or the instruction text
 * @param locator for particles, the locator (or bone) to emit from; empty for the rig's base
 * @param script  for particles, optional {@code key=value} settings
 */
public record AnimationEvent(float time, Type type, String value, String locator, String script) {
    public enum Type {
        /** Blockbench "Sound" channel: plays a registered or vanilla sound at the rig. */
        SOUND,
        /** Blockbench "Particle" channel: spawns a vanilla particle at a locator. */
        PARTICLE,
        /** Blockbench "Instructions" channel: a free-form name for game code to react to. */
        INSTRUCTION
    }
}

package net.paulem.krimson.mobs.animation;

import net.paulem.krimson.mobs.CustomMobType;
import net.paulem.krimson.models.blockbench.anim.BbAnimation;
import net.paulem.krimson.models.blockbench.rig.ModelInstance;
import org.bukkit.Color;

/**
 * The GeckoLib-ish part of the system: a small per-instance state machine that decides,
 * every tick, which of the mob's animations should be playing on its {@link ModelInstance}
 * rig, and asks it to cross-fade there when the decision changes.
 *
 * <p>Walking and idling are inferred from the mob's movement. Actions last exactly as long as
 * their Blockbench animation, so there is no duration to keep in sync by hand.
 */
public final class MobAnimationController {
    private static final float FADE_SECONDS = 0.15F;
    private static final Color HURT_TINT = Color.fromRGB(255, 120, 120);
    private static final float HURT_TINT_SECONDS = 0.2F;

    private final CustomMobType<?> type;
    private final ModelInstance rig;

    private MobAnimState state = MobAnimState.IDLE;
    private float actionRemaining;
    private float hurtTintRemaining;

    public MobAnimationController(CustomMobType<?> type, ModelInstance rig) {
        this.type = type;
        this.rig = rig;
        enter(MobAnimState.IDLE);
    }

    public MobAnimState state() {
        return state;
    }

    /** True while an action is playing, i.e. while the mob should not start another one. */
    public boolean isActing() {
        return state == MobAnimState.ACTION;
    }

    /** Flashes the model red and plays the "hurt" animation, if any, over the current one. */
    public void triggerHurt() {
        if (state == MobAnimState.DEATH) {
            return;
        }
        rig.setTint(HURT_TINT);
        hurtTintRemaining = HURT_TINT_SECONDS;
        BbAnimation hurt = type.findAnimation("hurt");
        if (hurt != null) {
            rig.playOverlay(hurt.name, 0.05F);
        }
    }

    /**
     * Plays an animation once, to its end, before movement takes over again.
     *
     * @param animation a state name declared by the type, or an animation name in the bbmodel
     * @return how long it lasts in seconds, or 0 if there is no such animation
     */
    public float playAction(String animation) {
        BbAnimation found = type.findAnimation(animation);
        return found == null ? 0.0F : playAction(animation, found.length);
    }

    /** Same as {@link #playAction(String)}, for {@code seconds}: meant for looping animations. */
    public float playAction(String animation, float seconds) {
        BbAnimation found = type.findAnimation(animation);
        if (found == null || state == MobAnimState.DEATH) {
            return 0.0F;
        }
        state = MobAnimState.ACTION;
        actionRemaining = seconds;
        rig.play(found.name, FADE_SECONDS);
        return seconds;
    }

    /** @return how long the death animation lasts in seconds, or 0 if there is none */
    public float triggerDeath() {
        rig.setTint(null);
        enter(MobAnimState.DEATH);
        BbAnimation death = type.findAnimation("death");
        return death == null ? 0.0F : death.length;
    }

    /**
     * Advances the state machine.
     *
     * @param deltaSeconds real time since the last call
     * @param moving       whether the backing entity is currently under way
     */
    public void tick(float deltaSeconds, boolean moving) {
        if (hurtTintRemaining > 0.0F) {
            hurtTintRemaining -= deltaSeconds;
            if (hurtTintRemaining <= 0.0F) {
                rig.setTint(null);
            }
        }
        if (state == MobAnimState.DEATH) {
            return;
        }
        if (state == MobAnimState.ACTION) {
            actionRemaining -= deltaSeconds;
            if (actionRemaining > 0.0F) {
                return;
            }
        }
        MobAnimState desired = moving ? MobAnimState.WALK : MobAnimState.IDLE;
        if (desired != state) {
            enter(desired);
        }
    }

    private void enter(MobAnimState newState) {
        state = newState;
        BbAnimation animation = type.findAnimation(newState.name());
        if (animation == null && newState == MobAnimState.WALK) {
            // Gliding around while idling still beats a frozen model.
            animation = type.findAnimation(MobAnimState.IDLE.name());
        }
        if (animation != null) {
            rig.play(animation.name, FADE_SECONDS);
        } else {
            rig.stop(FADE_SECONDS);
        }
    }
}

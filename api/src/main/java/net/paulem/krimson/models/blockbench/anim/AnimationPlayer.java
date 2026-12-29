package net.paulem.krimson.models.blockbench.anim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Playback state for one rig: a base animation with a short cross-fade out of the previous
 * pose, plus any number of overlays added on top of it.
 *
 * <p>Overlays are additive, exactly like Blockbench previewing two animations at once: a
 * flinch or a breathing loop can run without interrupting the attack underneath it.
 *
 * <p>Pure logic — no Bukkit types — so it can be unit tested without a server.
 */
public final class AnimationPlayer {
    /** Layout of a sampled bone transform: pos xyz, rot xyz (degrees), scale xyz. */
    public static final int POS = 0;
    public static final int ROT = 3;
    public static final int SCALE = 6;
    public static final int STRIDE = 9;

    private static final float[] REST = {0, 0, 0, 0, 0, 0, 1, 1, 1};
    private static final float END_FADE_SECONDS = 0.12F;

    private BbAnimation current;
    private float elapsed;
    private float speed = 1.0F;
    private boolean paused;

    private final Map<String, float[]> fadeFrom = new HashMap<>();
    private float fadeDuration;
    private float fadeElapsed;

    private final List<Overlay> overlays = new ArrayList<>();
    private final float[] overlayPose = new float[STRIDE];

    private Consumer<AnimationEvent> eventListener = event -> { };

    private static final class Overlay {
        final BbAnimation animation;
        final float fadeSeconds;
        float elapsed;
        float weight;
        boolean stopping;

        Overlay(BbAnimation animation, float fadeSeconds) {
            this.animation = animation;
            this.fadeSeconds = fadeSeconds;
            this.weight = fadeSeconds <= 0.0F ? 1.0F : 0.0F;
        }
    }

    public BbAnimation current() {
        return current;
    }

    public float elapsed() {
        return elapsed;
    }

    public float speed() {
        return speed;
    }

    public void setSpeed(float speed) {
        this.speed = speed;
    }

    public boolean paused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    /** Receives every {@link AnimationEvent} as playback passes it, base and overlays alike. */
    public void setEventListener(Consumer<AnimationEvent> listener) {
        this.eventListener = listener;
    }

    /**
     * Bones the playing animations actually displace. The rig uses this to decide which
     * hidden parts to reveal, so it must reflect the animations in effect right now.
     */
    public Set<String> movedBones() {
        if (overlays.isEmpty()) {
            return current == null ? Collections.emptySet() : current.movedBones();
        }
        Set<String> moved = new HashSet<>();
        if (current != null) {
            moved.addAll(current.movedBones());
        }
        for (Overlay overlay : overlays) {
            moved.addAll(overlay.animation.movedBones());
        }
        return moved;
    }

    public void play(BbAnimation animation, float fadeSeconds) {
        changeBase(animation, fadeSeconds);
    }

    public void stop(float fadeSeconds) {
        changeBase(null, fadeSeconds);
    }

    /** Adds {@code animation} on top of whatever is playing; restarts it if already running. */
    public void playOverlay(BbAnimation animation, float fadeSeconds) {
        overlays.removeIf(overlay -> overlay.animation == animation);
        overlays.add(new Overlay(animation, fadeSeconds));
    }

    public void stopOverlay(String animationName) {
        for (Overlay overlay : overlays) {
            if (overlay.animation.name.equals(animationName)) {
                overlay.stopping = true;
            }
        }
    }

    private void changeBase(BbAnimation next, float fadeSeconds) {
        // Snapshot the pose actually on screen, mid-fade included, so interrupting a fade
        // does not make the rig jump.
        Set<String> bones = new HashSet<>(fadeFrom.keySet());
        if (current != null) {
            bones.addAll(current.trackedBones());
        }
        Map<String, float[]> snapshot = new HashMap<>();
        for (String bone : bones) {
            float[] pose = new float[STRIDE];
            sampleBase(bone, pose);
            snapshot.put(bone, pose);
        }
        fadeFrom.clear();
        fadeFrom.putAll(snapshot);

        current = next;
        elapsed = 0.0F;
        fadeDuration = Math.max(0.0F, fadeSeconds);
        fadeElapsed = 0.0F;
    }

    /** Advances playback. Called once per rig tick with the real elapsed seconds. */
    public void update(float deltaSeconds) {
        if (paused) {
            return;
        }
        if (fadeElapsed < fadeDuration) {
            fadeElapsed = Math.min(fadeDuration, fadeElapsed + deltaSeconds);
        }

        // Listeners are free to start another animation, so everything is settled first and
        // the events that were passed are only delivered at the end.
        List<AnimationEvent> passed = new ArrayList<>();
        float step = deltaSeconds * speed;

        if (current != null) {
            float previous = elapsed;
            elapsed += step;
            current.collectEvents(previous, elapsed, passed);
            if (current.loopMode == BbAnimation.LoopMode.ONCE && current.isFinished(elapsed)) {
                stop(END_FADE_SECONDS);
            }
        }

        for (Iterator<Overlay> iterator = overlays.iterator(); iterator.hasNext(); ) {
            Overlay overlay = iterator.next();
            float previous = overlay.elapsed;
            overlay.elapsed += step;
            overlay.animation.collectEvents(previous, overlay.elapsed, passed);
            if (overlay.animation.loopMode == BbAnimation.LoopMode.ONCE
                    && overlay.elapsed >= overlay.animation.length - overlay.fadeSeconds) {
                overlay.stopping = true;
            }
            float change = overlay.fadeSeconds <= 0.0F ? 1.0F : deltaSeconds / overlay.fadeSeconds;
            overlay.weight = Math.max(0.0F, Math.min(1.0F,
                    overlay.weight + (overlay.stopping ? -change : change)));
            if (overlay.stopping && overlay.weight <= 0.0F) {
                iterator.remove();
            }
        }

        passed.forEach(eventListener);
    }

    /** True while the pose is still changing, i.e. while the rig needs packets. */
    public boolean isAnimating() {
        if (paused) {
            return false;
        }
        if (fadeElapsed < fadeDuration || !overlays.isEmpty()) {
            return true;
        }
        return current != null && !current.isFinished(elapsed);
    }

    /** Writes the current transform for {@code boneName} into {@code out}. */
    public void sample(String boneName, float[] out) {
        sampleBase(boneName, out);
        for (Overlay overlay : overlays) {
            sampleRaw(overlay.animation, boneName,
                    overlay.animation.localTime(overlay.elapsed), overlayPose);
            for (int i = 0; i < SCALE; i++) {
                out[i] += overlayPose[i] * overlay.weight;
            }
            for (int i = SCALE; i < STRIDE; i++) {
                out[i] *= 1.0F + (overlayPose[i] - 1.0F) * overlay.weight;
            }
        }
    }

    private void sampleBase(String boneName, float[] out) {
        if (current == null) {
            System.arraycopy(REST, 0, out, 0, STRIDE);
        } else {
            sampleRaw(current, boneName, current.localTime(elapsed), out);
        }
        if (fadeElapsed >= fadeDuration) {
            return;
        }
        float blend = fadeElapsed / fadeDuration;
        blend = blend * blend * (3.0F - 2.0F * blend);
        float[] from = fadeFrom.getOrDefault(boneName, REST);
        for (int i = 0; i < STRIDE; i++) {
            float difference = out[i] - from[i];
            if (i >= ROT && i < SCALE) {
                // Angles take the short way round, so leaving a full spin does not unwind it.
                difference = (float) Math.IEEEremainder(difference, 360.0);
            }
            out[i] = from[i] + difference * blend;
        }
    }

    private static void sampleRaw(BbAnimation animation, String boneName, float localTime,
                                  float[] out) {
        BbAnimation.BoneTrack track = animation.tracks.get(boneName);
        if (track == null) {
            System.arraycopy(REST, 0, out, 0, STRIDE);
            return;
        }
        boolean loop = animation.loopMode == BbAnimation.LoopMode.LOOP;
        track.position.sample(localTime, loop, out, POS);
        track.rotation.sample(localTime, loop, out, ROT);
        track.scale.sample(localTime, loop, out, SCALE);
    }
}

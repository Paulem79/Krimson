package net.paulem.krimson.models.blockbench.anim;

import java.util.*;

/** One Blockbench animation: per-bone position / rotation / scale tracks. */
public final class BbAnimation {
    public enum LoopMode {
        /** Restart from 0 forever. */
        LOOP,
        /** Play once, then stop and fall back to the rest pose. */
        ONCE,
        /** Play once, then freeze on the final frame. */
        HOLD;

        public static LoopMode parse(String raw) {
            if (raw == null) {
                return ONCE;
            }
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "loop" -> LOOP;
                case "hold" -> HOLD;
                default -> ONCE;
            };
        }
    }

    public enum Interpolation { LINEAR, CATMULLROM, BEZIER, STEP;
        public static Interpolation parse(String raw) {
            if (raw == null) {
                return LINEAR;
            }
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "catmullrom", "smooth" -> CATMULLROM;
                case "bezier" -> BEZIER;
                case "step" -> STEP;
                default -> LINEAR;
            };
        }
    }

    /**
     * One keyframe. {@code pre} is the value approached from the left and {@code post} the one
     * left towards the right; they only differ on Blockbench's split ("discontinuous") keyframes.
     */
    public static final class Keyframe {
        public final float time;
        public final Interpolation interpolation;
        public final float[] pre;
        public final float[] post;

        /** Bezier handles relative to this keyframe, per axis; {@code null} unless bezier. */
        public float[] leftTime, leftValue, rightTime, rightValue;

        public Keyframe(float time, Interpolation interpolation, float[] pre, float[] post) {
            this.time = time;
            this.interpolation = interpolation;
            this.pre = pre;
            this.post = post;
        }
    }

    /** A sorted keyframe list for one channel of one bone. */
    public static final class Channel {
        public final List<Keyframe> keyframes = new ArrayList<>();
        private final float defaultValue;

        Channel(float defaultValue) {
            this.defaultValue = defaultValue;
        }

        void sort() {
            keyframes.sort((a, b) -> Float.compare(a.time, b.time));
        }

        public boolean isEmpty() {
            return keyframes.isEmpty();
        }

        /** True if any keyframe departs from the channel's rest value. */
        boolean moves() {
            for (Keyframe k : keyframes) {
                for (int axis = 0; axis < 3; axis++) {
                    if (Math.abs(k.pre[axis] - defaultValue) > 1.0E-5F
                            || Math.abs(k.post[axis] - defaultValue) > 1.0E-5F) {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * Samples all three axes at {@code time} into {@code dst}, following the same rules as
         * Blockbench's own preview: a segment is smooth as soon as either end is, and smooth
         * loops take their tangents from across the loop point.
         */
        public void sample(float time, boolean loop, float[] dst, int offset) {
            int n = keyframes.size();
            if (n == 0) {
                dst[offset] = dst[offset + 1] = dst[offset + 2] = defaultValue;
                return;
            }
            Keyframe first = keyframes.get(0);
            Keyframe last = keyframes.get(n - 1);
            if (time < first.time) {
                System.arraycopy(first.pre, 0, dst, offset, 3);
                return;
            }
            if (time >= last.time) {
                System.arraycopy(last.post, 0, dst, offset, 3);
                return;
            }

            int i = 0;
            while (keyframes.get(i + 1).time <= time) {
                i++;
            }
            Keyframe k0 = keyframes.get(i);
            Keyframe k1 = keyframes.get(i + 1);

            if (k0.interpolation == Interpolation.STEP) {
                System.arraycopy(k0.post, 0, dst, offset, 3);
                return;
            }

            float t = (time - k0.time) / (k1.time - k0.time);
            boolean smooth = k0.interpolation == Interpolation.CATMULLROM
                    || k1.interpolation == Interpolation.CATMULLROM;
            boolean bezier = k0.interpolation == Interpolation.BEZIER
                    || k1.interpolation == Interpolation.BEZIER;

            Keyframe before = i > 0 ? keyframes.get(i - 1) : null;
            Keyframe after = i + 2 < n ? keyframes.get(i + 2) : null;
            if (loop && n >= 3) {
                before = before == null ? keyframes.get(n - 2) : before;
                after = after == null ? keyframes.get(1) : after;
            }

            for (int axis = 0; axis < 3; axis++) {
                float from = k0.post[axis];
                float to = k1.pre[axis];
                if (smooth) {
                    dst[offset + axis] = catmullRom(
                            before == null ? from : before.post[axis], from, to,
                            after == null ? to : after.pre[axis], t);
                } else if (bezier) {
                    dst[offset + axis] = bezier(k0, k1, axis, time);
                } else {
                    dst[offset + axis] = from + (to - from) * t;
                }
            }
        }
    }

    /** Uniform Catmull-Rom, matching Blockbench's "smooth" keyframe interpolation. */
    public static float catmullRom(float p0, float p1, float p2, float p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        return 0.5F * ((2.0F * p1)
                + (-p0 + p2) * t
                + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * t2
                + (-p0 + 3.0F * p1 - 3.0F * p2 + p3) * t3);
    }

    /** Evaluates the bezier segment {@code k0 -> k1} at {@code time}, solving x(u) by bisection. */
    private static float bezier(Keyframe k0, Keyframe k1, int axis, float time) {
        float gap = k1.time - k0.time;
        float outTime = k0.rightTime == null ? 0.0F : Math.max(0.0F, Math.min(gap, k0.rightTime[axis]));
        float inTime = k1.leftTime == null ? 0.0F : Math.max(-gap, Math.min(0.0F, k1.leftTime[axis]));
        float outValue = k0.rightValue == null ? 0.0F : k0.rightValue[axis];
        float inValue = k1.leftValue == null ? 0.0F : k1.leftValue[axis];

        float low = 0.0F;
        float high = 1.0F;
        for (int i = 0; i < 16; i++) {
            float middle = (low + high) / 2.0F;
            if (cubic(k0.time, k0.time + outTime, k1.time + inTime, k1.time, middle) < time) {
                low = middle;
            } else {
                high = middle;
            }
        }
        float from = k0.post[axis];
        float to = k1.pre[axis];
        return cubic(from, from + outValue, to + inValue, to, (low + high) / 2.0F);
    }

    private static float cubic(float a, float b, float c, float d, float u) {
        float v = 1.0F - u;
        return v * v * v * a + 3.0F * v * v * u * b + 3.0F * v * u * u * c + u * u * u * d;
    }

    /** All three channels for a single bone. */
    public static final class BoneTrack {
        public final Channel position = new Channel(0.0F);
        public final Channel rotation = new Channel(0.0F);
        public final Channel scale = new Channel(1.0F);

        void sort() {
            position.sort();
            rotation.sort();
            scale.sort();
        }

        boolean moves() {
            return position.moves() || rotation.moves() || scale.moves();
        }
    }

    public final String name;
    /** Length in seconds, as authored in Blockbench. */
    public final float length;
    public final LoopMode loopMode;
    public final Map<String, BoneTrack> tracks = new LinkedHashMap<>();
    /** Sounds, particles and instructions, sorted by time once loading is finished. */
    public final List<AnimationEvent> events = new ArrayList<>();

    private Set<String> movedBonesCache;

    public BbAnimation(String name, float length, LoopMode loopMode) {
        this.name = name;
        this.length = length;
        this.loopMode = loopMode;
    }

    public BoneTrack track(String boneName) {
        return tracks.computeIfAbsent(boneName, key -> new BoneTrack());
    }

    public void finishLoading() {
        tracks.values().forEach(BoneTrack::sort);
        events.sort(Comparator.comparingDouble(AnimationEvent::time));
    }

    /**
     * Adds to {@code out} every event passed while playback went from {@code from} (included)
     * to {@code to} (excluded), both in unwrapped elapsed seconds.
     */
    void collectEvents(float from, float to, List<AnimationEvent> out) {
        if (events.isEmpty() || to <= from) {
            return;
        }
        if (loopMode != LoopMode.LOOP || length <= 1.0E-6F) {
            // The end is inclusive once reached: an event on the last frame must still fire.
            boolean finishing = from < length && to >= length;
            for (AnimationEvent event : events) {
                if (event.time() >= from && (event.time() < to || (finishing && event.time() <= length))) {
                    out.add(event);
                }
            }
            return;
        }
        for (int lap = (int) (from / length); lap * length < to; lap++) {
            for (AnimationEvent event : events) {
                float at = lap * length + event.time();
                if (event.time() < length && at >= from && at < to) {
                    out.add(event);
                }
            }
        }
    }

    public Set<String> trackedBones() {
        return Collections.unmodifiableSet(tracks.keySet());
    }

    /** Bones whose keyframes actually leave the rest pose. Used to gate visibility. */
    public Set<String> movedBones() {
        if (movedBonesCache == null) {
            Set<String> moved = new LinkedHashSet<>();
            tracks.forEach((bone, track) -> {
                if (track.moves()) {
                    moved.add(bone);
                }
            });
            movedBonesCache = Collections.unmodifiableSet(moved);
        }
        return movedBonesCache;
    }

    /**
     * Maps elapsed playback time onto the animation's own timeline.
     *
     * @return the local time in seconds, clamped or wrapped per {@link LoopMode}
     */
    public float localTime(float elapsedSeconds) {
        if (length <= 1.0E-6F) {
            return 0.0F;
        }
        if (loopMode == LoopMode.LOOP) {
            float t = elapsedSeconds % length;
            return t < 0.0F ? t + length : t;
        }
        return Math.min(elapsedSeconds, length);
    }

    /** True once a non-looping animation has run past its end. */
    public boolean isFinished(float elapsedSeconds) {
        return loopMode != LoopMode.LOOP && elapsedSeconds >= length;
    }
}

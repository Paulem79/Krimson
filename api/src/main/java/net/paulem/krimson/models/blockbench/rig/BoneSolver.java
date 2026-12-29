package net.paulem.krimson.models.blockbench.rig;

import net.paulem.krimson.models.blockbench.anim.AnimationPlayer;
import net.paulem.krimson.models.blockbench.model.BbBone;
import net.paulem.krimson.models.blockbench.model.BbModel;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns a pose into one world matrix per bone, in Blockbench units (1 = 1/16 block,
 * +Y up, feet at y = 0).
 *
 * <p>Per bone the local transform is
 * {@code T(origin + animPos) * Rz * Ry * Rx * S * T(-origin)} — the same order vanilla
 * {@code ModelPart} and Blockbench use, so poses match the Blockbench preview.
 *
 * <p><b>Blockbench vs. Minecraft facing.</b> Blockbench models face {@code +Z} while a
 * Minecraft entity with yaw 0 faces {@code -Z}. That mismatch is a single rigid 180°
 * turn of the <em>whole posed assembly</em> — every bone's origin, rotation and the
 * cubes hanging off it are all still expressed consistently in Blockbench's own space.
 * {@code ModelInstance} applies that turn exactly once, to the {@code root} matrix
 * passed into {@link #solve}. Because it sits outside the entire parent/child chain,
 * conjugating it in only cancels out again once you multiply the chain out — so bones
 * underneath must use their rotation values completely unchanged, with no extra sign
 * flips of any kind. Applying a <em>second</em>, per-bone conversion on top (as this
 * class used to, toggled by matching bone names like "arm"/"leg"/"head" and by
 * whitelisting specific animation names) double-transforms roughly half the rig and is
 * exactly what produced heads/props coming out upside-down or mirrored in some poses
 * but not others: the two "fixes" were fighting each other. There is now exactly one
 * rotation rule and it applies identically to every bone, in every animation, all the
 * time.
 *
 * <p>Matrices are allocated once per bone and rewritten in place, since this runs for
 * every rig on every tick.
 */
public final class BoneSolver {
    private static final float MIN_SCALE = 1.0E-3F;

    private final BbModel model;
    private final Map<String, Matrix4f> world = new HashMap<>();
    private final float[] pose = new float[AnimationPlayer.STRIDE];

    private String lookBone;
    private float lookYaw;
    private float lookPitch;

    public BoneSolver(BbModel model) {
        this.model = model;
        for (String name : model.bones.keySet()) {
            world.put(name, new Matrix4f());
        }
    }

    /** Turns one bone on top of its animation; positive is right and down, as in Minecraft. */
    public void setLook(String bone, float yaw, float pitch) {
        this.lookBone = bone;
        this.lookYaw = yaw;
        this.lookPitch = pitch;
    }

    /**
     * Solves every bone.
     *
     * @param root   transform applied above the model root — carries the rig's yaw and
     *               scale, so those flow into every part automatically
     * @param player pose source, or {@code null} for the rest pose
     */
    public void solve(Matrix4f root, AnimationPlayer player) {
        for (BbBone bone : model.roots) {
            solveBone(bone, root, player);
        }
    }

    private void solveBone(BbBone bone, Matrix4f parent, AnimationPlayer player) {
        if (player != null) {
            player.sample(bone.name, pose);
        } else {
            pose[AnimationPlayer.POS] = pose[AnimationPlayer.POS + 1] =
                    pose[AnimationPlayer.POS + 2] = 0.0F;
            pose[AnimationPlayer.ROT] = pose[AnimationPlayer.ROT + 1] =
                    pose[AnimationPlayer.ROT + 2] = 0.0F;
            pose[AnimationPlayer.SCALE] = pose[AnimationPlayer.SCALE + 1] =
                    pose[AnimationPlayer.SCALE + 2] = 1.0F;
        }

        Matrix4f out = world.get(bone.name);
        out.set(parent);
        out.translate(bone.origin[0] + pose[AnimationPlayer.POS],
                bone.origin[1] + pose[AnimationPlayer.POS + 1],
                bone.origin[2] + pose[AnimationPlayer.POS + 2]);

        float rotX = bone.rotation[0] + pose[AnimationPlayer.ROT];
        float rotY = bone.rotation[1] + pose[AnimationPlayer.ROT + 1];
        float rotZ = bone.rotation[2] + pose[AnimationPlayer.ROT + 2];


        if (bone.name.equals(lookBone)) {
            // Yaw first, about the upright axis, so a tilted neck does not roll the head.
            rotateZyx(out, 0.0F, -lookYaw, 0.0F);
            rotX -= lookPitch;
        }
        rotateZyx(out, rotX, rotY, rotZ);

        // Never quite zero, as in Blockbench: a flattened matrix has lost its rotation, and the
        // part would spin wildly on its way back.
        float sx = Math.max(MIN_SCALE, pose[AnimationPlayer.SCALE]);
        float sy = Math.max(MIN_SCALE, pose[AnimationPlayer.SCALE + 1]);
        float sz = Math.max(MIN_SCALE, pose[AnimationPlayer.SCALE + 2]);
        if (sx != 1.0F || sy != 1.0F || sz != 1.0F) {
            out.scale(sx, sy, sz);
        }
        out.translate(-bone.origin[0], -bone.origin[1], -bone.origin[2]);

        for (BbBone child : bone.children) {
            solveBone(child, out, player);
        }
    }

    public Matrix4f matrixOf(String boneName) {
        return world.get(boneName);
    }

    /** Applies Z, then Y, then X, in degrees — the one and only rotation rule, for every bone. */
    public static void rotateZyx(Matrix4f matrix, float degX, float degY, float degZ) {
        if (degZ != 0.0F) {
            matrix.rotateZ((float) Math.toRadians(degZ));
        }
        if (degY != 0.0F) {
            matrix.rotateY((float) Math.toRadians(degY));
        }
        if (degX != 0.0F) {
            matrix.rotateX((float) Math.toRadians(degX));
        }
    }
}

package net.paulem.krimson.models.blockbench.rig;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.paulem.krimson.models.blockbench.anim.AnimationEvent;
import net.paulem.krimson.models.blockbench.anim.AnimationPlayer;
import net.paulem.krimson.models.blockbench.anim.BbAnimation;
import net.paulem.krimson.models.blockbench.model.BbBone;
import net.paulem.krimson.models.blockbench.model.BbModel;
import net.paulem.krimson.packets.entity.VirtualDisplayEntity;
import net.paulem.krimson.packets.entity.VirtualEntityManager;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.*;
import java.util.function.Consumer;

/**
 * One posed instance of the model in the world.
 *
 * <p>Each {@link RigPart} gets a packet-only {@link VirtualDisplayEntity} anchored at the
 * rig's base location; all the motion lives in each display's transformation matrix.
 * Nothing here is a real Bukkit entity — the rig is visible only to players the
 * {@link VirtualEntityManager} has added as viewers, and disappears with zero server-side
 * entity bookkeeping when it does.
 *
 * <p><b>The transform.</b> For a part in bone {@code B} with baked-geometry centre
 * {@code c}, let
 * <pre>  M = W_B · T(pivot) · Rz·Ry·Rx · T(-pivot)     (Blockbench units)</pre>
 * The client draws an item display's model centred on the entity <em>and turned half way
 * round the Y axis</em>, so a baked vertex at model coordinate {@code g} sits at
 * {@code Ry(180) · (g - 8)/16} blocks before the transform. Solving for the matrix that
 * lands it at {@code M · (g - 8 + c)} gives:
 * <pre>  linear(T_display) = linear(M) · Ry(180),  translation(T_display) = M · c / 16</pre>
 * which is what {@link #partMatrix} builds.
 */
public final class ModelInstance {
    /** How far apart two matrices must be before it is worth sending a packet. */
    private static final float MATRIX_EPSILON = 1.0E-4F;

    /** Zero-scale matrix, used to park parts that should not be visible. */
    private static final Matrix4f HIDDEN = new Matrix4f().scale(0.0F);

    /** Identity of the rig, for keying it in the manager. */
    public final UUID id = UUID.randomUUID();

    private final BbModel model;
    private final RigManifest manifest;
    private final BoneSolver solver;
    private final AnimationPlayer player = new AnimationPlayer();
    private Consumer<String> instructionListener = instruction -> { };

    private final Map<String, VirtualDisplayEntity> displays = new LinkedHashMap<>();
    private final Map<String, Matrix4f> lastSent = new HashMap<>();
    private final Map<Color, Map<String, ItemStack>> itemsByTint = new HashMap<>();

    private Location base;
    private float yaw;
    private float scale = 1.0F;
    @Nullable
    private Color tint;
    private boolean ownerTicked;

    /** Set when something other than the animation changed the pose. */
    private boolean poseChanged = true;
    private boolean moved;

    private final Material carrier;
    private final int interpolationTicks;
    private final Vector3f originOffset;

    private final Matrix4f root = new Matrix4f();
    private final Matrix4f scratch = new Matrix4f();
    private final Vector3f center = new Vector3f();

    public ModelInstance(BbModel model, RigManifest manifest, Location base, float yaw,
                         Material carrier, int interpolationTicks,
                         Vector3f originOffset) {
        this.model = model;
        this.manifest = manifest;
        this.solver = new BoneSolver(model);
        this.base = upright(base);
        this.yaw = yaw;
        this.carrier = carrier;
        this.interpolationTicks = Math.max(1, interpolationTicks);
        this.originOffset = new Vector3f(originOffset);
        this.player.setEventListener(this::onEvent);
    }

    public BbModel model() {
        return model;
    }

    public AnimationPlayer player() {
        return player;
    }

    public Location base() {
        return base.clone();
    }

    public int displayCount() {
        return displays.size();
    }

    public float scale() {
        return scale;
    }

    public void setScale(float scale) {
        if (this.scale != scale) {
            this.scale = scale;
            poseChanged = true;
        }
    }

    public void setYaw(float yaw) {
        if (this.yaw != yaw) {
            this.yaw = yaw;
            poseChanged = true;
        }
    }

    /** Turns {@code bone} away from its animated pose, in degrees: right and down are positive. */
    public void setLook(String bone, float lookYaw, float lookPitch) {
        solver.setLook(bone, lookYaw, lookPitch);
        poseChanged = true;
    }

    /**
     * Multiplies every texture of the model by {@code tint}; {@code null} restores the
     * original colours.
     */
    public void setTint(@Nullable Color tint) {
        if (Objects.equals(this.tint, tint)) {
            return;
        }
        this.tint = tint;
        List<PacketWrapper<?>> packets = new ArrayList<>();
        for (RigPart part : manifest.parts()) {
            VirtualDisplayEntity display = displays.get(part.id);
            if (display != null) {
                display.setItemStack(itemFor(part));
                packets.add(display.itemPacket());
            }
        }
        broadcast(packets);
    }

    /** How far away, in blocks, players see this rig. Set it before or after {@link #spawn()}. */
    public void setViewRadius(double blocks) {
        for (VirtualDisplayEntity display : displays.values()) {
            display.setViewRadius(blocks);
            // The client's own limit is 64 blocks per unit; stay just above ours.
            display.setViewRange((float) (blocks / 64.0) + 0.25F);
        }
    }

    /** Receives the animation's "Instructions" keyframes, one call per line of text. */
    public void setInstructionListener(Consumer<String> listener) {
        this.instructionListener = listener;
    }

    /**
     * Marks the rig as ticked by whoever puppets it (a custom mob) instead of by its
     * {@code RigManager}, so its pose and position always advance together, and only once.
     */
    public void setOwnerTicked(boolean ownerTicked) {
        this.ownerTicked = ownerTicked;
    }

    public boolean isOwnerTicked() {
        return ownerTicked;
    }

    /**
     * Where a locator — or failing that, a bone's pivot — currently is in the world, facing
     * the way the rig does. Falls back to the rig's base for an unknown name.
     */
    public Location locate(String name) {
        BbModel.Locator locator = model.locators.get(name);
        BbBone bone = model.bones.get(locator == null ? name : locator.bone());
        Location location = base.clone();
        location.setYaw(yaw);
        if (bone == null) {
            return location;
        }
        float[] rest = locator == null ? bone.origin : locator.position();
        Vector3f point = solver.matrixOf(bone.name)
                .transformPosition(new Vector3f(rest[0], rest[1], rest[2]))
                .div(16.0F).add(originOffset);
        return location.add(point.x, point.y, point.z);
    }

    // ------------------------------------------------------------------- lifecycle

    /** Spawns every part's virtual display, already posed, so nothing pops in untransformed. */
    public void spawn() {
        solveInto();
        Set<String> revealed = player.movedBones();
        for (RigPart part : manifest.parts()) {
            Matrix4f initial = new Matrix4f(targetMatrix(part, revealed));

            VirtualDisplayEntity display = new VirtualDisplayEntity(VirtualDisplayEntity.Kind.ITEM, base);
            display.setItemStack(itemFor(part));
            display.setItemDisplayTransform(0); // ItemDisplayContext.NONE
            display.setBillboard(VirtualDisplayEntity.Billboard.FIXED);
            display.setTransformationMatrix(initial);
            display.setInterpolationDuration(interpolationTicks);
            display.setInterpolationDelay(0);
            display.setTeleportDuration(interpolationTicks);

            VirtualEntityManager.getInstance().register(display);
            displays.put(part.id, display);
            lastSent.put(part.id, initial);
        }
    }

    public void remove() {
        for (VirtualDisplayEntity display : displays.values()) {
            VirtualEntityManager.getInstance().unregister(display);
        }
        displays.clear();
        lastSent.clear();
    }

    /** True if the rig has no parts to show, e.g. removed already. */
    public boolean isBroken() {
        return displays.isEmpty();
    }

    /** Moves the rig; sent along with the pose on the next {@link #tick}. */
    public void teleport(Location location) {
        this.base = upright(location);
        this.moved = true;
    }

    /**
     * The displays' own yaw and pitch must stay at zero: the client would turn the parts by
     * them a second time, on top of the yaw already in every matrix.
     */
    private static Location upright(Location location) {
        Location upright = location.clone();
        upright.setYaw(0.0F);
        upright.setPitch(0.0F);
        return upright;
    }

    // ------------------------------------------------------------------- per tick

    /**
     * Advances the animation and pushes changed matrices.
     *
     * @param deltaSeconds real time since the previous update
     * @return how many entities were actually updated, for the debug readout
     */
    public int tick(float deltaSeconds) {
        boolean wasAnimating = player.isAnimating();
        player.update(deltaSeconds);
        if (isBroken()) {
            return 0; // an animation event removed the rig
        }

        List<PacketWrapper<?>> packets = new ArrayList<>();
        if (moved) {
            moved = false;
            for (VirtualDisplayEntity display : displays.values()) {
                packets.add(display.teleportPacket(base));
            }
        }

        // One extra pass after the animation settles, so the final frame is not skipped.
        int updated = 0;
        if (wasAnimating || player.isAnimating() || poseChanged) {
            poseChanged = false;
            updated = collectPose(packets);
        }
        broadcast(packets);
        return updated;
    }

    private int collectPose(List<PacketWrapper<?>> packets) {
        solveInto();
        Set<String> revealed = player.movedBones();
        int updated = 0;
        for (RigPart part : manifest.parts()) {
            Matrix4f target = targetMatrix(part, revealed);
            Matrix4f previous = lastSent.get(part.id);
            if (previous.equals(target, MATRIX_EPSILON)) {
                continue;
            }
            previous.set(target);
            VirtualDisplayEntity display = displays.get(part.id);
            display.setTransformationMatrix(target);
            packets.add(display.transformationPacket());
            updated++;
        }
        return updated;
    }

    /** Every part sits at the same place, so they all have the same viewers. */
    private void broadcast(List<PacketWrapper<?>> packets) {
        if (!displays.isEmpty()) {
            displays.values().iterator().next().broadcastBundle(packets);
        }
    }

    private void onEvent(AnimationEvent event) {
        if (event.type() == AnimationEvent.Type.INSTRUCTION) {
            instructionListener.accept(event.value());
        } else {
            AnimationEffects.play(event, this);
        }
    }

    private void solveInto() {
        root.identity();
        // Blockbench has this model facing -Z; the extra 180 turns it to face +Z, so a
        // rig yaw of 0 points the same way a player with yaw 0 does.
        root.rotateY((float) Math.toRadians(180.0F - yaw));
        if (scale != 1.0F) {
            root.scale(scale);
        }
        solver.solve(root, player);
    }

    private Matrix4f targetMatrix(RigPart part, Set<String> revealed) {
        return part.visibleByDefault || revealed.contains(part.bone) ? partMatrix(part) : HIDDEN;
    }

    /** Builds the display transform for one part. See the class comment for the algebra. */
    private Matrix4f partMatrix(RigPart part) {
        scratch.set(solver.matrixOf(part.bone));
        if (part.hasRotation()) {
            scratch.translate(part.pivot[0], part.pivot[1], part.pivot[2]);
            BoneSolver.rotateZyx(scratch, part.rotation[0], part.rotation[1],
                    part.rotation[2]);
            scratch.translate(-part.pivot[0], -part.pivot[1], -part.pivot[2]);
        }

        center.set(part.center[0], part.center[1], part.center[2]);
        scratch.transformPosition(center);

        scratch.rotateY((float) Math.PI).scale(part.scale);
        return scratch.setTranslation(center.x / 16.0F + originOffset.x,
                center.y / 16.0F + originOffset.y,
                center.z / 16.0F + originOffset.z);
    }

    private ItemStack itemFor(RigPart part) {
        return itemsByTint.computeIfAbsent(tint, ignored -> new HashMap<>())
                .computeIfAbsent(part.id, ignored -> buildItem(part));
    }

    private ItemStack buildItem(RigPart part) {
        // Built as a real Bukkit ItemStack first so we can use its item_model API, then
        // converted to the packet representation — the carrier item itself is irrelevant
        // beyond needing to exist, since item_model replaces the whole rendered model.
        org.bukkit.inventory.ItemStack bukkitStack = new org.bukkit.inventory.ItemStack(carrier);
        ItemMeta meta = bukkitStack.getItemMeta();
        meta.setItemModel(part.itemModel);
        if (tint != null) {
            CustomModelDataComponent data = meta.getCustomModelDataComponent();
            data.setColors(List.of(tint));
            meta.setCustomModelDataComponent(data);
        }
        bukkitStack.setItemMeta(meta);
        return SpigotConversionUtil.fromBukkitItemStack(bukkitStack);
    }

    // ------------------------------------------------------------------- controls

    public boolean play(String animationName, float fadeSeconds) {
        BbAnimation animation = model.animation(animationName);
        if (animation == null) {
            return false;
        }
        player.play(animation, fadeSeconds);
        poseChanged = true;
        return true;
    }

    /** Plays an animation on top of the current one, without interrupting it. */
    public boolean playOverlay(String animationName, float fadeSeconds) {
        BbAnimation animation = model.animation(animationName);
        if (animation == null) {
            return false;
        }
        player.playOverlay(animation, fadeSeconds);
        poseChanged = true;
        return true;
    }

    public void stop(float fadeSeconds) {
        player.stop(fadeSeconds);
        poseChanged = true;
    }
}

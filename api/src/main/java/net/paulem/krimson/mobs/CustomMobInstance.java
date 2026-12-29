package net.paulem.krimson.mobs;

import net.paulem.krimson.mobs.ai.KrimsonGoalSelector;
import net.paulem.krimson.mobs.animation.MobAnimationController;
import net.paulem.krimson.mobs.attack.AttackContext;
import net.paulem.krimson.mobs.attack.MobAttack;
import net.paulem.krimson.mobs.boss.BossController;
import net.paulem.krimson.models.blockbench.anim.AnimationEvent;
import net.paulem.krimson.models.blockbench.anim.BbAnimation;
import net.paulem.krimson.models.blockbench.rig.ModelInstance;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One living, spawned custom mob: the real Bukkit entity, the {@link CustomMobType} it was
 * spawned from, the Blockbench rig puppeting its body, and (if it's a boss) its
 * {@link BossController}. Look one of these up for any tracked entity via
 * {@link CustomMobManager#instanceOf(org.bukkit.entity.Entity)}.
 */
public final class CustomMobInstance {
    /** Instruction keyframe on which {@link #triggerAttack(Runnable)} lands its blow. */
    public static final String HIT_INSTRUCTION = "hit";

    private static final float MAX_LOOK_YAW = 55.0F;
    private static final float MAX_LOOK_PITCH = 35.0F;
    /** Blocks per tick under which a mob counts as standing still. */
    private static final double MOVING_THRESHOLD = 0.01;

    private final CustomMobType<?> type;
    private final Mob entity;
    private final ModelInstance rig;
    private final MobAnimationController animation;
    private final KrimsonGoalSelector brain;

    @Nullable
    private final BossController boss;

    @Nullable
    private AttackContext attack;
    @Nullable
    private Runnable pendingHit;

    private Location lastLocation;
    private float smoothedSpeed;
    private float lookYaw;
    private float lookPitch;
    private float dyingSeconds = -1.0F;

    CustomMobInstance(CustomMobType<?> type, Mob entity, ModelInstance rig, boolean freshlySpawned) {
        this.type = type;
        this.entity = entity;
        this.rig = rig;
        this.brain = new KrimsonGoalSelector(type.createGoals());
        this.lastLocation = entity.getLocation();
        rig.setInstructionListener(this::onInstruction);
        this.animation = new MobAnimationController(type, rig);
        // Last: a boss may start its entrance right away.
        this.boss = type.isBoss() ? new BossController(this, type.bossSettings(), freshlySpawned) : null;
    }

    public CustomMobType<?> type() {
        return type;
    }

    public Mob entity() {
        return entity;
    }

    public ModelInstance rig() {
        return rig;
    }

    public MobAnimationController animation() {
        return animation;
    }

    @Nullable
    public BossController boss() {
        return boss;
    }

    /** How many boss phases have been entered so far; always 0 for an ordinary mob. */
    public int phase() {
        return boss == null ? 0 : boss.phase();
    }

    // ------------------------------------------------------------------------- actions

    /** Plays any animation once, calling off the attack in progress if there is one. */
    public void playAction(String name) {
        attack = null;
        pendingHit = null;
        animation.playAction(name);
    }

    /** Plays the "attack" animation. */
    public void triggerAttack() {
        triggerAttack(() -> { });
    }

    /**
     * Plays the "attack" animation and runs {@code onHit} on its {@value #HIT_INSTRUCTION}
     * instruction keyframe, or right away if it has none.
     */
    public void triggerAttack(Runnable onHit) {
        animation.playAction("attack");
        BbAnimation found = type.findAnimation("attack");
        boolean timed = found != null && found.events.stream()
                .anyMatch(event -> event.type() == AnimationEvent.Type.INSTRUCTION
                        && event.value().equals(HIT_INSTRUCTION));
        if (timed) {
            pendingHit = onHit;
        } else {
            onHit.run();
        }
    }

    /** Starts a {@link MobAttack}: its animation plays, and its keyframes do the rest. */
    public void startAttack(MobAttack move, LivingEntity target) {
        if (animation.playAction(move.animation()) > 0.0F) {
            attack = new AttackContext(this, move, target);
        }
    }

    /** Whether the running attack, if any, still follows its target around. */
    public boolean isAiming() {
        return attack != null && attack.isAiming();
    }

    /** Turns the body towards {@code point}, by at most {@code maxDegrees}. */
    public void turnTowards(Location point, float maxDegrees) {
        Vector towards = point.toVector().subtract(entity.getLocation().toVector());
        if (towards.getX() * towards.getX() + towards.getZ() * towards.getZ() < 1.0E-4) {
            return;
        }
        float wanted = (float) Math.toDegrees(Math.atan2(-towards.getX(), towards.getZ()));
        float turn = Math.max(-maxDegrees, Math.min(maxDegrees, wrapDegrees(wanted - entity.getBodyYaw())));
        float yaw = entity.getBodyYaw() + turn;
        entity.setRotation(yaw, 0.0F);
        entity.setBodyYaw(yaw);
    }

    /** Shows the mob being hurt, without hurting it. */
    public void triggerHurt() {
        animation.triggerHurt();
    }

    /** Lets go of the entity: from now on only the rig remains, playing its death animation. */
    void triggerDeath() {
        attack = null;
        brain.stopAll(entity);
        float seconds = animation.triggerDeath();
        dyingSeconds = type.despawnAfterDeathSeconds() >= 0.0F ? type.despawnAfterDeathSeconds() : seconds;
        if (boss != null) {
            boss.dispose();
        }
    }

    boolean isDying() {
        return dyingSeconds >= 0.0F;
    }

    private void onInstruction(String instruction) {
        if (boss != null) {
            boss.onInstruction(instruction);
        }
        if (attack != null) {
            attack.attack().fire(instruction, attack);
        }
        if (pendingHit != null && instruction.equals(HIT_INSTRUCTION)) {
            Runnable hit = pendingHit;
            pendingHit = null;
            hit.run();
        }
        Consumer<CustomMobInstance> handler = type.instructionHandler(instruction);
        if (handler != null) {
            handler.accept(this);
        }
    }

    // ------------------------------------------------------------------------- ticking

    /**
     * Advances the mob: its AI, then its rig glued to where that took it.
     *
     * @return false once a dying mob is done and must be removed
     */
    boolean tick(float deltaSeconds) {
        if (isDying()) {
            rig.tick(deltaSeconds);
            dyingSeconds -= deltaSeconds;
            return dyingSeconds > 0.0F;
        }

        // Expiring potion effects reset the flag, so it is asserted continuously.
        entity.setInvisible(true);

        if (boss == null || !boss.isIntroPlaying()) {
            brain.tick(entity, deltaSeconds);
        }
        if (attack != null) {
            if (animation.isActing()) {
                attack.tick();
            } else {
                attack = null;
            }
        }

        Location current = entity.getLocation();
        if (current.distanceSquared(lastLocation) > 1.0E-6) {
            Vector offset = new Vector(type.rigOffset().x, type.rigOffset().y, type.rigOffset().z);
            rig.teleport(current.clone().add(offset));
        }
        // Horizontal movement only: gravity keeps a velocity on mobs that are standing still.
        double step = Math.hypot(current.getX() - lastLocation.getX(), current.getZ() - lastLocation.getZ());
        smoothedSpeed += (float) (step - smoothedSpeed) * 0.4F;
        lastLocation = current;

        rig.setYaw(entity.getBodyYaw());
        updateLook();
        animation.tick(deltaSeconds, smoothedSpeed > MOVING_THRESHOLD);
        rig.tick(deltaSeconds);

        if (boss != null) {
            boss.tick(deltaSeconds);
        }
        return true;
    }

    /** Turns the type's head bone towards the target, within what a neck can do. */
    private void updateLook() {
        if (type.headBone() == null) {
            return;
        }
        float wantedYaw = 0.0F;
        float wantedPitch = 0.0F;
        LivingEntity target = entity.getTarget();
        if (target != null && target.getWorld().equals(entity.getWorld())) {
            Vector towards = target.getEyeLocation().subtract(rig.locate(type.headBone())).toVector();
            double horizontal = Math.hypot(towards.getX(), towards.getZ());
            float yaw = (float) Math.toDegrees(Math.atan2(-towards.getX(), towards.getZ()));
            float pitch = (float) -Math.toDegrees(Math.atan2(towards.getY(), horizontal));
            wantedYaw = Math.max(-MAX_LOOK_YAW, Math.min(MAX_LOOK_YAW, wrapDegrees(yaw - entity.getBodyYaw())));
            wantedPitch = Math.max(-MAX_LOOK_PITCH, Math.min(MAX_LOOK_PITCH, pitch));
        }
        lookYaw += (wantedYaw - lookYaw) * 0.25F;
        lookPitch += (wantedPitch - lookPitch) * 0.25F;
        rig.setLook(type.headBone(), lookYaw, lookPitch);
    }

    private static float wrapDegrees(float degrees) {
        return (float) Math.IEEEremainder(degrees, 360.0);
    }

    /** Removes the rig (and boss bar, if any). Does not remove the backing entity. */
    void disposeVisuals() {
        if (!isDying()) {
            brain.stopAll(entity);
        }
        rig.remove();
        if (boss != null) {
            boss.dispose();
        }
    }
}

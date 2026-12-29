package net.paulem.krimson.mobs;

import net.kyori.adventure.text.Component;
import net.paulem.krimson.mobs.ai.KrimsonGoal;
import net.paulem.krimson.mobs.boss.BossSettings;
import net.paulem.krimson.models.Models;
import net.paulem.krimson.models.blockbench.BlockbenchDisplayModel;
import net.paulem.krimson.models.blockbench.anim.BbAnimation;
import net.paulem.krimson.packets.entity.VirtualEntityManager;
import net.paulem.krimson.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Mob;
import org.bukkit.event.entity.EntityDeathEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The full definition of one custom mob: what vanilla entity it is really made of, what
 * it looks like, what it plays when it does things, how strong it is, and how it thinks.
 *
 * <p>This is the mob equivalent of {@code CustomBlock}/{@code CustomItem}: a template you
 * register once (see {@link CustomMobs#register}) and then spawn many times via
 * {@link CustomMobs#spawn}.
 *
 * <h2>Body vs. brain</h2>
 * The body is real: the backing entity is a real vanilla NMS mob (kept invisible), which is
 * what gives it working physics, gravity, collisions and pathfinding for free - a Blockbench
 * item-display rig (see {@code BlockbenchDisplayModel}) is puppeted on top of it every tick,
 * which is how the giraffe/boss/reskinned-zombie all get their own texture and skeleton
 * despite being, mechanically, a real zombie/cow/ravager. Attributes
 * ({@link #attributeOverrides()}) are the same {@link Attribute} instances vanilla mobs are
 * tuned with.
 *
 * <p>The brain is not: AI ({@link #createGoals()}) is a list of {@link KrimsonGoal}s, written
 * entirely against the public {@code org.bukkit.entity.Mob} API - no
 * {@code net.minecraft.world.entity.ai.goal.Goal}, no {@code GoalSelector}. Vanilla's own
 * goal selector is wiped on spawn (see {@code CustomMobManager#spawn}) and never touched
 * again.
 *
 * @param <T> the Bukkit interface backing this mob's body (e.g. {@code org.bukkit.entity.Zombie},
 *            {@code org.bukkit.entity.Horse}) - any {@link Mob} subtype the server can spawn
 *            works, so adding a new body shape never requires an NMS class of your own
 */
public final class CustomMobType<T extends Mob> implements RegistryKey<NamespacedKey> {

    private final NamespacedKey key;
    private final Class<T> mobClass;
    private final Supplier<List<KrimsonGoal>> aiGoals;

    private final NamespacedKey modelKey;
    private final Map<String, String> animations;
    private final float modelScale;
    private final Vector3f rigOffset;

    private final Map<Attribute, Double> attributeOverrides;

    private final float despawnAfterDeathSeconds;
    private final double viewRadius;
    private final boolean silent;

    @Nullable
    private final Component name;

    @Nullable
    private final String headBone;

    private final Map<String, Consumer<CustomMobInstance>> instructionHandlers;
    private final Consumer<EntityDeathEvent> onDeath;

    @Nullable
    private final BossSettings bossSettings;

    @Nullable
    private final Consumer<T> onSpawn;

    private CustomMobType(Builder<T> builder) {
        this.key = builder.key;
        this.mobClass = builder.mobClass;
        this.aiGoals = builder.aiGoals;
        this.modelKey = builder.modelKey;
        this.animations = Map.copyOf(builder.animations);
        this.modelScale = builder.modelScale;
        this.rigOffset = builder.rigOffset;
        this.attributeOverrides = Map.copyOf(builder.attributeOverrides);
        this.despawnAfterDeathSeconds = builder.despawnAfterDeathSeconds;
        this.viewRadius = builder.viewRadius;
        this.silent = builder.silent;
        this.name = builder.name;
        this.headBone = builder.headBone;
        this.instructionHandlers = Map.copyOf(builder.instructionHandlers);
        this.onDeath = builder.onDeath;
        this.bossSettings = builder.bossSettings;
        this.onSpawn = builder.onSpawn;
    }

    /** @param mobClass the Bukkit entity interface to spawn, e.g. {@code org.bukkit.entity.Zombie.class} */
    public static <T extends Mob> Builder<T> builder(NamespacedKey key, Class<T> mobClass) {
        return new Builder<>(key, mobClass);
    }

    @Override
    public NamespacedKey getKey() {
        return key;
    }

    /** The Bukkit entity interface this mob is spawned as - see {@code org.bukkit.entity.World#spawn}. */
    public Class<T> mobClass() {
        return mobClass;
    }

    /** A new set of goals: they remember cooldowns and paths, so no two mobs may share them. */
    public List<KrimsonGoal> createGoals() {
        return aiGoals.get();
    }

    public NamespacedKey modelKey() {
        return modelKey;
    }

    /** State name ({@code "walk"}, {@code "attack"}, ...) -> animation name in the .bbmodel. */
    public Map<String, String> animations() {
        return animations;
    }

    public BlockbenchDisplayModel model() {
        return (BlockbenchDisplayModel) Models.REGISTRY.getOrThrow(modelKey);
    }

    /**
     * Finds the animation for a state: the one it was mapped to, or else the one that simply
     * has the same name in the bbmodel, whatever its case.
     *
     * @param name a state ({@code "walk"}) or directly an animation name
     */
    @Nullable
    public BbAnimation findAnimation(String name) {
        String wanted = animations.getOrDefault(name.toLowerCase(Locale.ROOT), name);
        Map<String, BbAnimation> available = model().getModel().animations;
        BbAnimation exact = available.get(wanted);
        if (exact != null) {
            return exact;
        }
        return available.values().stream()
                .filter(animation -> animation.name.equalsIgnoreCase(wanted))
                .findFirst().orElse(null);
    }

    public float modelScale() {
        return modelScale;
    }

    public Vector3f rigOffset() {
        return rigOffset;
    }

    public Map<Attribute, Double> attributeOverrides() {
        return attributeOverrides;
    }

    /** How long the body stays after death; negative to use the death animation's length. */
    public float despawnAfterDeathSeconds() {
        return despawnAfterDeathSeconds;
    }

    /** How far away, in blocks, players see the model. */
    public double viewRadius() {
        return viewRadius;
    }

    /** Whether the vanilla body's own sounds are muted. */
    public boolean silent() {
        return silent;
    }

    /** What death messages call it; without one, they name its vanilla body. */
    @Nullable
    public Component name() {
        return name;
    }

    /** The bone that turns towards the mob's target, if any. */
    @Nullable
    public String headBone() {
        return headBone;
    }

    /** Settles what the mob leaves behind; by default, whatever its vanilla body would. */
    public Consumer<EntityDeathEvent> onDeath() {
        return onDeath;
    }

    @Nullable
    public Consumer<CustomMobInstance> instructionHandler(String instruction) {
        return instructionHandlers.get(instruction);
    }

    public boolean isBoss() {
        return bossSettings != null;
    }

    @Nullable
    public BossSettings bossSettings() {
        return bossSettings;
    }

    @Nullable
    public Consumer<T> onSpawn() {
        return onSpawn;
    }

    public static final class Builder<T extends Mob> {
        private final NamespacedKey key;
        private final Class<T> mobClass;
        private Supplier<List<KrimsonGoal>> aiGoals = List::of;

        private NamespacedKey modelKey;
        private final Map<String, String> animations = new LinkedHashMap<>();
        private float modelScale = 1.0F;
        private Vector3f rigOffset = new Vector3f(0, 0, 0);

        private final Map<Attribute, Double> attributeOverrides = new LinkedHashMap<>();

        private float despawnAfterDeathSeconds = -1.0F;
        private double viewRadius = VirtualEntityManager.DEFAULT_VIEW_RADIUS;
        private boolean silent;

        @Nullable
        private Component name;

        @Nullable
        private String headBone;

        private final Map<String, Consumer<CustomMobInstance>> instructionHandlers = new HashMap<>();
        private Consumer<EntityDeathEvent> onDeath = event -> { };

        @Nullable
        private BossSettings bossSettings;

        @Nullable
        private Consumer<T> onSpawn;

        private Builder(NamespacedKey key, Class<T> mobClass) {
            this.key = key;
            this.mobClass = mobClass;
        }

        /**
         * Sets this mob's brain: {@code .ai(() -> List.of(new WanderGoal(1, 1.0), ...))}. Called
         * once per spawned mob. See {@code net.paulem.krimson.mobs.ai.goals} for the ready-made
         * ones ({@code WanderGoal}, {@code MeleeAttackGoal}, {@code AttackPatternGoal}, ...).
         */
        public Builder<T> ai(Supplier<List<KrimsonGoal>> goals) {
            this.aiGoals = goals;
            return this;
        }

        /** Which registered {@code BlockbenchDisplayModel} to puppet on this mob's body. */
        public Builder<T> model(NamespacedKey modelKey) {
            this.modelKey = modelKey;
            return this;
        }

        public Builder<T> model(NamespacedKey modelKey, float scale) {
            this.modelKey = modelKey;
            this.modelScale = scale;
            return this;
        }

        public Builder<T> rigOffset(float x, float y, float z) {
            this.rigOffset = new Vector3f(x, y, z);
            return this;
        }

        /**
         * Maps a state ({@code "idle"}, {@code "walk"}, {@code "attack"}, {@code "hurt"},
         * {@code "death"}) to a bbmodel animation name. Only needed when the names differ.
         */
        public Builder<T> animation(String state, String animationName) {
            this.animations.put(state.toLowerCase(Locale.ROOT), animationName);
            return this;
        }

        public Builder<T> attribute(Attribute attribute, double value) {
            this.attributeOverrides.put(attribute, value);
            return this;
        }

        /** How long the body stays after death; by default, as long as its death animation. */
        public Builder<T> despawnAfterDeathSeconds(float seconds) {
            this.despawnAfterDeathSeconds = seconds;
            return this;
        }

        /** How far away, in blocks, players see the model; 48 by default. */
        public Builder<T> viewRadius(double blocks) {
            this.viewRadius = blocks;
            return this;
        }

        /** What death messages call the mob. Not shown above its head. */
        public Builder<T> name(Component name) {
            this.name = name;
            return this;
        }

        /** Mutes the vanilla body, leaving only the sounds placed in the model's animations. */
        public Builder<T> silent() {
            this.silent = true;
            return this;
        }

        /** Makes a bone follow the mob's target with its gaze. */
        public Builder<T> headBone(String bone) {
            this.headBone = bone;
            return this;
        }

        /** Runs as the mob dies, e.g. to change its drops and experience. */
        public Builder<T> onDeath(Consumer<EntityDeathEvent> action) {
            this.onDeath = action;
            return this;
        }

        /** What an instruction keyframe does, whichever animation it is in: a heavy step, say. */
        public Builder<T> onInstruction(String instruction, Consumer<CustomMobInstance> action) {
            this.instructionHandlers.put(instruction, action);
            return this;
        }

        public Builder<T> boss(BossSettings settings) {
            this.bossSettings = settings;
            return this;
        }

        /** Runs right after the entity is constructed, before it's added to the world. */
        public Builder<T> onSpawn(Consumer<T> onSpawn) {
            this.onSpawn = onSpawn;
            return this;
        }

        public CustomMobType<T> build() {
            if (modelKey == null) {
                throw new IllegalStateException("CustomMobType " + key + " has no model() set");
            }
            return new CustomMobType<>(this);
        }
    }
}

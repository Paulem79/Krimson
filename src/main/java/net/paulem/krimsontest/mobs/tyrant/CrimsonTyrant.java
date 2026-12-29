package net.paulem.krimsontest.mobs.tyrant;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.paulem.krimson.mobs.CustomMobInstance;
import net.paulem.krimson.mobs.CustomMobType;
import net.paulem.krimson.mobs.ai.Targeting;
import net.paulem.krimson.mobs.ai.goals.AttackPatternGoal;
import net.paulem.krimson.mobs.ai.goals.TargetNearestPlayerGoal;
import net.paulem.krimson.mobs.ai.goals.WanderGoal;
import net.paulem.krimson.mobs.attack.MobAttack;
import net.paulem.krimson.mobs.boss.BossController;
import net.paulem.krimson.mobs.boss.BossSettings;
import net.paulem.krimson.ui.font.LetterTitle;
import net.paulem.krimsontest.fonts.PluginFonts;
import net.paulem.krimsontest.models.PluginModels;
import net.paulem.krimsontest.sounds.PluginSounds;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.List;

/**
 * Karmazoth, the Crimson Tyrant: a complete boss fight. Animations, sounds and the timing of
 * every blow are in {@code crimson_tyrant.bbmodel}; what is here is only what those
 * keyframes do.
 */
public final class CrimsonTyrant {
    private static final String BAR_NAME = "KARMAZOTH";
    private static final Component NAME = Component.text("Karmazoth, le Tyran Écarlate", TextColor.color(0xE0343E));

    private static final double ERUPTION_RADIUS = 2.2;
    private static final int ERUPTION_WARNING_TICKS = 20;

    private static final MobAttack SLASH = MobAttack.builder("slash")
            .range(0, 6).cooldown(30).weight(4)
            .on("commit", attack -> attack.commit())
            .on("trail", attack -> {
                TyrantEffects.spawn(Particle.SWEEP_ATTACK, attack.at("blade_mid"), 2, 0.3, 0.0, null);
                TyrantEffects.glow(attack.at("blade_mid"), 14, 0.35, 2.2F);
                TyrantEffects.glow(attack.at("blade_tip"), 14, 0.3, 2.6F);
            })
            .on("hit", attack -> attack.damage(attack.inCone(5.5, 150), 11, 0.9, 0.3))
            .build();

    private static final MobAttack SLAM = MobAttack.builder("slam")
            .range(0, 7).cooldown(80).weight(3)
            .on("commit", attack -> attack.commit())
            .on("hit", attack -> {
                Location center = attack.at("claw");
                center.setY(attack.entity().getLocation().getY());
                TyrantEffects.impact(center, 6.0);
                attack.damage(attack.within(center, 4.5), 15, 0.7, 0.75);
            })
            .build();

    private static final MobAttack TAIL_SWEEP = MobAttack.builder("tail_sweep")
            .range(0, 5).cooldown(100).weight(2)
            .on("commit", attack -> attack.commit())
            .on("sweep", attack -> {
                Location tail = attack.at("tail_tip");
                TyrantEffects.spawn(Particle.SWEEP_ATTACK, tail, 1, 0.2, 0.0, null);
                TyrantEffects.glow(tail, 10, 0.3, 2.0F);
                attack.damageOnce(attack.within(attack.entity().getLocation(), 5.5), 8, 1.3, 0.35);
            })
            .build();

    private static final MobAttack CHARGE = MobAttack.builder("charge")
            .range(8, 28).cooldown(140).weight(4)
            .on("scrape", attack -> TyrantEffects.step(attack.at("sole_r")))
            .on("commit", attack -> attack.commit())
            .on("dash", attack -> attack.dash(0.95))
            .on("stop", attack -> attack.dash(0.0))
            .onTick(attack -> {
                if (attack.isDashing()) {
                    TyrantEffects.spawn(Particle.FLAME, attack.at("heart"), 8, 0.5, 0.02, null);
                    TyrantEffects.step(attack.entity().getLocation());
                    attack.damageOnce(attack.within(attack.entity().getLocation(), 2.8), 14, 1.6, 0.6);
                }
            })
            .build();

    private static final MobAttack BARRAGE = MobAttack.builder("barrage")
            .range(7, 40).cooldown(160).weight(3)
            .on("gather", attack -> TyrantEffects.gather(attack.at("halo_center")))
            .on("shoot", attack -> {
                Location halo = attack.at("halo_center");
                PluginSounds.TYRANT_SLASH.play(halo, 1.2F, 1.7F);
                CrimsonShard.fire(attack.entity(), attack.target(), halo);
            })
            .build();

    private static final MobAttack ERUPTION = MobAttack.builder("eruption")
            .range(0, 30).cooldown(220).weight(4).fromPhase(1)
            .on("plant", attack -> {
                attack.commit();
                TyrantEffects.impact(attack.at("blade_mid"), 3.0);
            })
            .on("mark", attack -> {
                for (Player player : attack.entity().getLocation().getNearbyPlayers(30, Targeting::isTargetable)) {
                    attack.marks().add(player.getLocation());
                    // One where they stand, the others around: running straight is not enough.
                    for (int i = 0; i < 3; i++) {
                        Vector offset = Vector.getRandom().subtract(new Vector(0.5, 0.0, 0.5))
                                .setY(0).multiply(12.0);
                        attack.marks().add(player.getLocation().add(offset));
                    }
                }
                attack.marks().forEach(at -> TyrantEffects.mark(at, ERUPTION_RADIUS, ERUPTION_WARNING_TICKS));
            })
            .on("erupt", attack -> attack.marks().forEach(at -> {
                TyrantEffects.geyser(at);
                attack.damageOnce(attack.within(at, ERUPTION_RADIUS), 13, 0.2, 1.1);
            }))
            .build();

    private CrimsonTyrant() {
        /* utility class */
    }

    public static CustomMobType<IronGolem> create(NamespacedKey key) {
        return CustomMobType.builder(key, IronGolem.class)
                .model(PluginModels.CRIMSON_TYRANT.getKey(), 1.25F)
                .name(NAME)
                .viewRadius(80)
                .headBone("head")
                .silent()
                .attribute(Attribute.SCALE, 1.6)
                .attribute(Attribute.MAX_HEALTH, 400.0)
                .attribute(Attribute.ARMOR, 8.0)
                .attribute(Attribute.MOVEMENT_SPEED, 0.28)
                .attribute(Attribute.KNOCKBACK_RESISTANCE, 1.0)
                .attribute(Attribute.STEP_HEIGHT, 1.5)
                .attribute(Attribute.FOLLOW_RANGE, 64.0)
                .onDeath(event -> {
                    event.getDrops().clear();
                    event.getDrops().add(ItemStack.of(Material.NETHER_STAR));
                    event.setDroppedExp(500);
                })
                .ai(() -> List.of(
                        new TargetNearestPlayerGoal(0, 48.0),
                        new AttackPatternGoal(1, 1.0, 12,
                                List.of(SLASH, SLAM, TAIL_SWEEP, CHARGE, BARRAGE, ERUPTION)),
                        new WanderGoal(2, 0.5)))
                .onInstruction("step_r", tyrant -> TyrantEffects.step(tyrant.rig().locate("sole_r")))
                .onInstruction("step_l", tyrant -> TyrantEffects.step(tyrant.rig().locate("sole_l")))
                .onInstruction("rumble", tyrant -> TyrantEffects.rumble(tyrant.rig().base(), 3.0))
                .onInstruction("burst", tyrant -> TyrantEffects.impact(tyrant.rig().base(), 7.0))
                .onInstruction("roar", CrimsonTyrant::roar)
                .onInstruction("roar_wave", tyrant -> {
                    Location mouth = tyrant.rig().locate("mouth");
                    TyrantEffects.roarWave(mouth, mouth.getDirection().setY(0).normalize());
                })
                .onInstruction("leak", tyrant -> {
                    Location heart = tyrant.rig().locate("heart");
                    TyrantEffects.glow(heart, 30, 0.5, 2.5F);
                    TyrantEffects.spawn(Particle.LAVA, heart, 8, 0.4, 0.0, null);
                })
                .onInstruction("kneel", tyrant -> TyrantEffects.impact(tyrant.rig().base(), 4.0))
                .onInstruction("shatter", tyrant -> TyrantEffects.shatter(tyrant.rig().base().add(0, 2.5, 0)))
                .boss(BossSettings.builder(PluginFonts.framedBossName(BAR_NAME))
                        .color(BossBar.Color.RED)
                        .flags(BossBar.Flag.DARKEN_SCREEN)
                        .range(56)
                        .intro("spawn", introTitle(), "title")
                        .music(PluginSounds.TYRANT_THEME, 40.0)
                        .phase(0.66, boss -> enrage(boss, 0.31, 0.7F))
                        .phase(0.33, boss -> enrage(boss, 0.35, 0.5F))
                        .build())
                .build();
    }

    private static LetterTitle introTitle() {
        return LetterTitle.builder(PluginFonts.BOSS_TITLE, "DÉBUT DU COMBAT")
                .subtitle(NAME)
                .ticksPerLetter(2)
                .hold(45, 15)
                .onLetter(PluginSounds.TYRANT_LETTER::playAttached)
                .build();
    }

    /** Each phase opens with a roar, and makes the fight faster. */
    private static void enrage(BossController boss, double speed, float roarPitch) {
        boss.entity().getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(speed);
        boss.mob().playAction("roar");
        TyrantEffects.glow(boss.mob().rig().locate("heart"), 80, 1.0, 3.0F);
        PluginSounds.TYRANT_CRYSTAL.play(boss.entity().getLocation(), 3.0F, roarPitch);
    }

    /** Pushes back whoever is too close to a roaring Tyrant. */
    private static void roar(CustomMobInstance tyrant) {
        Location center = tyrant.rig().base();
        for (Player player : center.getNearbyPlayers(9.0, Targeting::isTargetable)) {
            Vector push = player.getLocation().subtract(center).toVector().setY(0);
            if (push.lengthSquared() > 1.0E-4) {
                player.setVelocity(push.normalize().multiply(1.1).setY(0.35));
            }
        }
    }
}

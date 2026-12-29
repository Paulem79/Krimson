package net.paulem.krimsontest.mobs.tyrant;

import net.paulem.krimson.KrimsonPlugin;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** The Crimson Tyrant's particle effects. */
final class TyrantEffects {
    static final Color CRIMSON = Color.fromRGB(0xE01A35);
    static final Color EMBER = Color.fromRGB(0xFF8A30);
    private static final Color ASH = Color.fromRGB(0x1A1322);

    private TyrantEffects() {
        /* utility class */
    }

    /** Spawns particles that are visible from the whole arena, not just from 32 blocks. */
    static <T> void spawn(Particle particle, Location at, int count, double spread, double speed, T data) {
        at.getWorld().spawnParticle(particle, at, count, spread, spread, spread, speed, data, true);
    }

    static void glow(Location at, int count, double spread, float size) {
        spawn(Particle.DUST_COLOR_TRANSITION, at, count, spread, 0.0,
                new Particle.DustTransition(EMBER, CRIMSON, size));
    }

    /** The block one is standing on, for debris that match the ground. */
    static BlockData groundAt(Location location) {
        Block block = location.getBlock();
        for (int depth = 0; depth < 4; depth++, block = block.getRelative(0, -1, 0)) {
            if (block.isSolid()) {
                return block.getBlockData();
            }
        }
        return Material.BLACKSTONE.createBlockData();
    }

    static void step(Location sole) {
        spawn(Particle.BLOCK, sole, 14, 0.35, 0.1, groundAt(sole));
        spawn(Particle.DUST, sole, 3, 0.3, 0.0, new Particle.DustOptions(ASH, 2.0F));
    }

    /** Debris thrown up and a ring of dust running outwards. */
    static void impact(Location center, double radius) {
        BlockData ground = groundAt(center);
        spawn(Particle.BLOCK, center.clone().add(0, 0.3, 0), 120, 1.1, 0.4, ground);
        spawn(Particle.LAVA, center.clone().add(0, 0.3, 0), 22, 0.8, 0.0, null);
        spawn(Particle.EXPLOSION, center.clone().add(0, 0.5, 0), 3, 0.8, 0.0, null);
        overTime(radius, 8, ringRadius -> ring(center, ringRadius, 5.0, point -> {
            spawn(Particle.BLOCK, point, 3, 0.15, 0.2, ground);
            glow(point.add(0, 0.2, 0), 1, 0.05, 1.8F);
        }));
    }

    /** One ripple of the roar, leaving the mouth. */
    static void roarWave(Location mouth, Vector forward) {
        Vector side = new Vector(-forward.getZ(), 0.0, forward.getX());
        overTime(4.5, 9, radius -> {
            Location center = mouth.clone().add(forward.clone().multiply(radius * 0.7));
            int points = 14 + (int) (radius * 6);
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0 * i / points;
                Location point = center.clone().add(side.clone().multiply(Math.cos(angle) * radius * 0.6))
                        .add(0, Math.sin(angle) * radius * 0.6, 0);
                glow(point, 1, 0.0, 0.9F);
            }
        });
    }

    /** Ground breaking up while something is digging its way out. */
    static void rumble(Location center, double radius) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 26; i++) {
            double angle = random.nextDouble(Math.PI * 2.0);
            double distance = Math.sqrt(random.nextDouble()) * radius;
            Location point = center.clone().add(Math.cos(angle) * distance, 0.1, Math.sin(angle) * distance);
            spawn(Particle.BLOCK, point, 5, 0.15, 0.3, groundAt(point));
            if (i % 4 == 0) {
                spawn(Particle.FLAME, point, 2, 0.1, 0.06, null);
            }
        }
    }

    /** The warning drawn on the ground before an eruption. */
    static void mark(Location center, double radius, int ticks) {
        new BukkitRunnable() {
            private int age;

            @Override
            public void run() {
                double closing = radius * (1.0 - (double) age / ticks);
                ring(center, radius, 3.0, point -> glow(point.add(0, 0.15, 0), 1, 0.0, 1.1F));
                ring(center, closing, 3.0, point -> spawn(Particle.FLAME, point.add(0, 0.15, 0), 1, 0.0, 0.0, null));
                age += 2;
                if (age >= ticks) {
                    cancel();
                }
            }
        }.runTaskTimer(KrimsonPlugin.getInstance(), 0L, 2L);
    }

    /** A column of fire and rock. */
    static void geyser(Location center) {
        BlockData ground = groundAt(center);
        overTime(7.0, 7, height -> {
            Location at = center.clone().add(0, height, 0);
            spawn(Particle.BLOCK, at, 30, 0.6, 0.3, ground);
            spawn(Particle.FLAME, at, 26, 0.45, 0.05, null);
            glow(at, 14, 0.5, 2.6F);
        });
        spawn(Particle.LAVA, center.clone().add(0, 0.5, 0), 24, 0.6, 0.0, null);
    }

    /** Embers streaming in towards the halo. */
    static void gather(Location center) {
        World world = center.getWorld();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 24; i++) {
            Vector offset = new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian())
                    .normalize().multiply(4.5);
            world.spawnParticle(Particle.TRAIL, center.clone().add(offset), 1, 0, 0, 0, 0,
                    new Particle.Trail(center, i % 2 == 0 ? CRIMSON : EMBER, 14), true);
        }
    }

    /** The end: everything the core held bursts out. */
    static void shatter(Location heart) {
        spawn(Particle.EXPLOSION_EMITTER, heart, 1, 0.0, 0.0, null);
        spawn(Particle.FLASH, heart, 1, 0.0, 0.0, null);
        spawn(Particle.BLOCK, heart, 220, 1.4, 0.6, Material.REDSTONE_BLOCK.createBlockData());
        spawn(Particle.BLOCK, heart, 160, 1.4, 0.6, Material.OBSIDIAN.createBlockData());
        spawn(Particle.SOUL_FIRE_FLAME, heart, 60, 0.4, 0.25, null);
        overTime(9.0, 12, radius -> ring(heart, radius, 3.0, point -> glow(point, 1, 0.05, 2.4F)));
    }

    /** Runs {@code step} with a value growing from 0 to {@code to} over {@code ticks}. */
    private static void overTime(double to, int ticks, DoubleConsumer step) {
        new BukkitRunnable() {
            private int age;

            @Override
            public void run() {
                age++;
                step.accept(to * age / ticks);
                if (age >= ticks) {
                    cancel();
                }
            }
        }.runTaskTimer(KrimsonPlugin.getInstance(), 0L, 1L);
    }

    private static void ring(Location center, double radius, double pointsPerBlock,
                             Consumer<Location> each) {
        int points = Math.max(1, (int) (Math.PI * 2.0 * radius * pointsPerBlock / 2.0));
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            each.accept(center.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
        }
    }
}

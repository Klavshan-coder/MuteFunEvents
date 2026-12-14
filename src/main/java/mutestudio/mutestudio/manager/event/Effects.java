package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.event.Specs;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.List;

final class Effects {

    private static final double FULL_CIRCLE = Math.PI * 2;
    private static final double DEGREES_TO_RADIANS = Math.PI / 180;

    private Effects() {
    }

    static void circle(Location base, Specs.CircleParticles circle, long tick) {
        if (circle == null) {
            return;
        }
        Location center = base.clone().add(circle.offset());
        double rotation = tick * circle.rotationSpeed() * DEGREES_TO_RADIANS;
        if (circle.first() != null) {
            for (int point = 0; point < circle.firstPoints(); point++) {
                double angle = rotation * circle.firstRotate() + FULL_CIRCLE * point / circle.firstPoints();
                circle.first().spawn(center.clone().add(Math.cos(angle) * circle.radius(), 0, Math.sin(angle) * circle.radius()), 1);
            }
        }
        if (circle.second() != null) {
            for (int point = 0; point < circle.secondPoints(); point++) {
                double angle = FULL_CIRCLE * point / circle.secondPoints();
                circle.second().spawn(center.clone().add(Math.cos(angle) * circle.radius(), 0, Math.sin(angle) * circle.radius()), 1);
            }
        }
    }

    static void ring(Location center, ParticleSpec particle, double radius, int points) {
        if (particle == null) {
            return;
        }
        for (int point = 0; point < points; point++) {
            double angle = FULL_CIRCLE * point / points;
            particle.spawn(center.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
        }
    }

    static void all(Location location, Collection<ParticleSpec> particles) {
        for (ParticleSpec particle : particles) {
            if (particle != null) {
                particle.spawn(location);
            }
        }
    }

    static void spawn(ParticleSpec particle, Location location) {
        if (particle != null) {
            particle.spawn(location);
        }
    }

    static void play(SoundSpec sound, Location location) {
        if (sound != null) {
            sound.play(location);
        }
    }

    static void debris(Location center, List<Material> materials, int amount, double speed) {
        debris(center, materials, amount, speed, 1.5);
    }

    static void debris(Location center, List<Material> materials, int amount, double speed, double spread) {
        World world = center.getWorld();
        if (world == null || materials.isEmpty()) {
            return;
        }
        int perMaterial = Math.max(1, amount / materials.size());
        for (Material material : materials) {
            world.spawnParticle(Particle.BLOCK, center, perMaterial, spread, spread, spread, speed, material.createBlockData(), true);
        }
    }

    static BlockDisplay blockDisplay(Location location, Material material, float size) {
        World world = location.getWorld();
        return world.spawn(location, BlockDisplay.class, display -> {
            display.setBlock(material.createBlockData());
            display.setPersistent(false);
            display.setTeleportDuration(1);
            float half = size / 2f;
            display.setTransformation(new Transformation(new Vector3f(-half, -half, -half),
                    new AxisAngle4f((float) Randoms.between(0, FULL_CIRCLE), 1, 1, 0), new Vector3f(size, size, size),
                    new AxisAngle4f()));
        });
    }

    static BlockDisplay cube(Location location, Material material, float size, Vector offset) {
        World world = location.getWorld();
        return world.spawn(location, BlockDisplay.class, display -> {
            display.setBlock(material.createBlockData());
            display.setPersistent(false);
            display.setTeleportDuration(1);
            float half = size / 2f;
            display.setTransformation(new Transformation(
                    new Vector3f((float) offset.getX() - half, (float) offset.getY() - half, (float) offset.getZ() - half),
                    new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f()));
        });
    }

    static Vector randomHorizontal(double length) {
        double angle = Randoms.between(0, FULL_CIRCLE);
        return new Vector(Math.cos(angle) * length, 0, Math.sin(angle) * length);
    }
}

package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

public record MeteorSettings(
        Set<Material> impactBlocks,
        boolean fixedCount,
        int fixedAmount,
        int countMin,
        int countMax,
        Body body,
        List<Material> blocks,
        Fall fall,
        double impactRadius,
        double maxDamage,
        double dropChance,
        double dropLift,
        double dropSpread,
        Specs.ItemTrail itemTrail,
        Breaking breaking,
        Visuals visuals,
        SoundSpec shardsSound,
        SoundSpec impactSound,
        SoundSpec breakSound) implements EventExtras {

    private static final double MIN_SPEED = 0.1;

    public record Body(float size, float pitch, double coreRadius, double edgeRadius, int edgeChance) {
    }

    public record Fall(int height, double speed, double tiltMin, double tiltMax, int intervalTicks, int maxSeconds) {
    }

    public record Glass(Material material, int count, double height, int lifetimeTicks, double speed, double lift, double drag) {
    }

    public record Magma(Material material, int lifetimeTicks, int fallStartTicks, double speedMin, double speedMax, double drag,
                        double fallSpeed, double spread, double height, double burstHeight) {
    }

    public record Breaking(List<Material> sequence, int stepTicks, Glass glass, Magma magma) {
    }

    public record Rods(ParticleSpec particle, int lines, int points, double stepMin, double stepMax, double jitter) {
    }

    public record Rings(ParticleSpec particle, int count, double radiusMin, double radiusMax, double yMin, double yMax) {
    }

    public record Visuals(double trailHeight, ParticleSpec trailFire, ParticleSpec trailSmoke, ParticleSpec blast,
                          ParticleSpec smoke, ParticleSpec sparks, ParticleSpec cloud, int cloudRepeat,
                          ParticleSpec shatter, int shatterSteps, List<ParticleSpec> breakStep, Rods rods, Rings rings,
                          ParticleSpec sparkle, ParticleSpec shardSpawn, ParticleSpec shardFly, ParticleSpec shardFall) {
    }

    public static MeteorSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "meteor");
        ConfigurationSection count = Sections.child(section, "count");
        ConfigurationSection body = Sections.child(section, "body");
        ConfigurationSection fall = Sections.child(section, "fall");
        ConfigurationSection impact = Sections.child(section, "impact");
        ConfigurationSection drops = Sections.child(section, "drops");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        int min = Math.max(1, count.getInt("min", 1));
        List<Material> blocks = Parsers.materialList(section.getStringList("blocks"), logger, "meteor.blocks");
        return new MeteorSettings(
                Parsers.materials(section.getStringList("impact-blocks"), logger, "meteor.impact-blocks"),
                count.getBoolean("fixed", false),
                Math.max(1, count.getInt("amount", 1)),
                min,
                Math.max(min, count.getInt("max", min)),
                new Body((float) Math.max(0.1, body.getDouble("size", 3)),
                        (float) Math.max(0.05, body.getDouble("pitch", 0.622)),
                        Math.max(0, body.getDouble("core-radius", 1.0)),
                        Math.max(0, body.getDouble("edge-radius", 1.5)),
                        Math.max(0, Math.min(100, body.getInt("edge-chance", 30)))),
                blocks.isEmpty() ? List.of(Material.MAGMA_BLOCK) : blocks,
                new Fall(Math.max(10, fall.getInt("height", 70)),
                        Math.max(MIN_SPEED, fall.getDouble("speed", 1.8)),
                        fall.getDouble("tilt-min", 0.3),
                        fall.getDouble("tilt-max", 0.6),
                        Math.max(1, fall.getInt("interval", 5)),
                        Math.max(1, fall.getInt("max-seconds", 10))),
                Math.max(1, impact.getDouble("radius", 5)),
                Math.max(0, impact.getDouble("max-damage", 20)),
                Math.max(0, drops.getDouble("chance", 70)),
                drops.getDouble("lift", 0.2),
                drops.getDouble("spread", 0.1),
                Specs.trail(Sections.child(section, "item-trail"), logger),
                parseBreaking(Sections.child(section, "break"), logger),
                parseVisuals(Sections.child(section, "particles"), logger),
                Parsers.soundSpec(sounds, "shards", logger),
                Parsers.soundSpec(sounds, "impact", logger),
                Parsers.soundSpec(sounds, "break", logger));
    }

    private static Breaking parseBreaking(ConfigurationSection section, Logger logger) {
        ConfigurationSection glass = Sections.child(section, "glass");
        ConfigurationSection magma = Sections.child(section, "magma");
        return new Breaking(
                Parsers.materialList(section.getStringList("sequence"), logger, "meteor.break.sequence"),
                ticks(section.getDouble("step-seconds", 0.7)),
                new Glass(Parsers.material(glass.getString("material"), Material.WHITE_STAINED_GLASS, logger, "meteor.break.glass"),
                        Math.max(0, glass.getInt("count", 10)),
                        glass.getDouble("height", -1.6),
                        ticks(glass.getDouble("lifetime", 1.9)),
                        glass.getDouble("speed", 0.6),
                        glass.getDouble("lift", 0.07),
                        glass.getDouble("drag", 0.92)),
                new Magma(Parsers.material(magma.getString("material"), Material.MAGMA_BLOCK, logger, "meteor.break.magma"),
                        ticks(magma.getDouble("lifetime", 1.5)),
                        ticks(magma.getDouble("fall-start", 0.75)),
                        magma.getDouble("speed-min", 0.09),
                        magma.getDouble("speed-max", 0.13),
                        magma.getDouble("drag", 0.92),
                        magma.getDouble("fall-speed", 0.1),
                        magma.getDouble("spread", 0.32),
                        magma.getDouble("height", -1.1),
                        magma.getDouble("burst-height", 2.0)));
    }

    private static Visuals parseVisuals(ConfigurationSection section, Logger logger) {
        ConfigurationSection cloud = Sections.child(section, "cloud");
        ConfigurationSection shatter = Sections.child(section, "shatter");
        ConfigurationSection rods = Sections.child(section, "finale-rods");
        ConfigurationSection rings = Sections.child(section, "finale-ring");
        return new Visuals(
                section.getDouble("trail-height", 1.1),
                Specs.particle(section, "trail-fire", logger),
                Specs.particle(section, "trail-smoke", logger),
                Specs.particle(section, "blast", logger),
                Specs.particle(section, "smoke", logger),
                Specs.particle(section, "sparks", logger),
                Specs.particle(cloud, logger),
                Math.max(1, cloud.getInt("repeat", 1)),
                Specs.particle(shatter, logger),
                Math.max(1, shatter.getInt("steps", 1)),
                Specs.particles(Sections.child(section, "break-step"), logger),
                new Rods(Specs.particle(rods, logger),
                        Math.max(0, rods.getInt("lines", 10)),
                        Math.max(1, rods.getInt("points", 20)),
                        rods.getDouble("step-min", 0.12),
                        rods.getDouble("step-max", 0.5),
                        rods.getDouble("jitter", 0.5)),
                new Rings(Specs.particle(rings, logger),
                        Math.max(0, rings.getInt("rings", 10)),
                        rings.getDouble("radius-min", 5.1),
                        rings.getDouble("radius-max", 7.4),
                        rings.getDouble("y-min", -0.5),
                        rings.getDouble("y-max", 0.35)),
                Specs.particle(section, "sparkle", logger),
                Specs.particle(section, "shard-spawn", logger),
                Specs.particle(section, "shard-fly", logger),
                Specs.particle(section, "shard-fall", logger));
    }

    private static int ticks(double seconds) {
        return (int) Math.max(1, Math.round(seconds * 20));
    }
}

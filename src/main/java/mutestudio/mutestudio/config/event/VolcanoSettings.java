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

public record VolcanoSettings(
        Material craterBlock,
        Material launchBlock,
        Eruption eruption,
        double launchPower,
        double launchSpread,
        double liftMin,
        double liftMax,
        Specs.ItemTrail trail,
        int ambientTicks,
        Smoke smoke,
        ParticleSpec ash,
        SoundSpec warningSound,
        SoundSpec eruptionSound,
        SoundSpec ambientSound,
        int ambientSoundInterval,
        SoundSpec moodSound,
        double moodMin,
        double moodMax,
        Finale finale) implements EventExtras {

    public record Eruption(int interval, int delay, int minItems, int maxItems, int waveLength, int gapMin, int gapMax) {
    }

    public record Smoke(ParticleSpec particle, int columns, double yStep, int lifeMin, int lifeMax, double xMin, double xMax,
                        double zMin, double zMax, Set<Material> ventMaterials, int ventRadius, int ventDown, int ventUp,
                        double ventYOffset, boolean onlySurface, int fallbackRadius) {
    }

    public record Sparks(int count, ParticleSpec particle, double power, double drag, double gravity, double fallSpeed,
                         int lifetimeTicks) {
    }

    public record Finale(boolean enabled, SoundSpec sound, List<ParticleSpec> centerParticles,
                         List<ParticleSpec> groundParticles, List<Material> debrisBlocks, int debrisCount,
                         ParticleSpec debrisParticle, double debrisSpeed, boolean stopEvent, double stopDelay,
                         int afterWaves, double afterWaveDelay, double beforeEnd, double height, double fuse,
                         double spawnSpread, double spawnUp, String timerColor, double blastHeight, Sparks sparks) {
    }

    public static VolcanoSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "volcano");
        ConfigurationSection eruption = Sections.child(section, "eruption");
        ConfigurationSection launch = Sections.child(section, "launch");
        ConfigurationSection ambient = Sections.child(section, "ambient");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        ConfigurationSection mood = Sections.child(sounds, "mood");
        int minItems = Math.max(1, eruption.getInt("min-items", 1));
        int gapMin = Math.max(0, eruption.getInt("gap-min", 3));
        return new VolcanoSettings(
                Parsers.material(section.getString("crater-block"), Material.BEDROCK, logger, "volcano.crater-block"),
                Parsers.material(section.getString("launch-block"), Material.BARRIER, logger, "volcano.launch-block"),
                new Eruption(Math.max(1, eruption.getInt("interval", 7)),
                        Math.max(0, eruption.getInt("delay", 1)),
                        minItems,
                        Math.max(minItems, eruption.getInt("max-items", 3)),
                        Math.max(0, eruption.getInt("wave-length", 0)),
                        gapMin,
                        Math.max(gapMin, eruption.getInt("gap-max", gapMin))),
                launch.getDouble("power", 1.0),
                launch.getDouble("spread", 1.0),
                launch.getDouble("lift-min", 0.6),
                launch.getDouble("lift-max", 2.0),
                Specs.trail(Sections.child(section, "item-trail"), logger),
                Math.max(1, ambient.getInt("interval-ticks", 2)),
                parseSmoke(Sections.child(ambient, "smoke"), logger),
                Specs.particle(ambient, "ash", logger),
                Parsers.soundSpec(sounds, "warning", logger),
                Parsers.soundSpec(sounds, "eruption", logger),
                Parsers.soundSpec(sounds, "ambient", logger),
                Math.max(1, sounds.getInt("ambient-interval", 30)),
                Parsers.soundSpec(mood, "sound", logger),
                Math.max(1, mood.getDouble("period-min", 13.2)),
                Math.max(1, mood.getDouble("period-max", 23.2)),
                parseFinale(Sections.child(section, "finale"), logger));
    }

    private static Smoke parseSmoke(ConfigurationSection section, Logger logger) {
        ConfigurationSection drift = Sections.child(section, "drift");
        ConfigurationSection vents = Sections.child(section, "vents");
        int lifeMin = Math.max(1, section.getInt("life-min", 20));
        return new Smoke(Specs.particle(section, logger),
                Math.max(0, section.getInt("columns", 21)),
                section.getDouble("y-step", 0.2),
                lifeMin,
                Math.max(lifeMin, section.getInt("life-max", 100)),
                drift.getDouble("x-min", -0.3),
                drift.getDouble("x-max", 0.1),
                drift.getDouble("z-min", -0.2),
                drift.getDouble("z-max", 0.2),
                Parsers.materials(vents.getStringList("materials"), logger, "volcano.ambient.smoke.vents"),
                Math.max(0, vents.getInt("radius", 16)),
                Math.max(0, vents.getInt("down", 16)),
                Math.max(0, vents.getInt("up", 4)),
                vents.getDouble("y-offset", 0),
                vents.getBoolean("only-surface", true),
                Math.max(0, vents.getInt("fallback-radius", 1)));
    }

    private static Finale parseFinale(ConfigurationSection section, Logger logger) {
        ConfigurationSection particles = Sections.child(section, "particles");
        ConfigurationSection debris = Sections.child(section, "debris");
        ConfigurationSection sparks = Sections.child(section, "sparks");
        return new Finale(section.getBoolean("enabled", true),
                Parsers.soundSpec(section, "sound", logger),
                Specs.particles(Sections.child(particles, "center"), logger),
                Specs.particles(Sections.child(particles, "ground"), logger),
                Parsers.materialList(debris.getStringList("blocks"), logger, "volcano.finale.debris.blocks"),
                Math.max(0, debris.getInt("count", 300)),
                Specs.particle(debris, logger),
                debris.getDouble("speed", 0.8),
                section.getBoolean("stop-event", true),
                Math.max(0, section.getDouble("stop-delay", 0.2)),
                Math.max(0, section.getInt("after-waves", 15)),
                Math.max(0.05, section.getDouble("after-wave-delay", 4.25)),
                Math.max(0, section.getDouble("before-end", 16.3)),
                section.getDouble("height", 31),
                Math.max(0, section.getDouble("fuse", 5)),
                section.getDouble("spawn-spread", 0.02),
                section.getDouble("spawn-up", 0.2),
                section.getString("timer-color", ""),
                section.getDouble("blast-height", 1),
                new Sparks(Math.max(0, sparks.getInt("count", 4)),
                        Specs.particle(sparks, logger),
                        sparks.getDouble("power", 0.27),
                        sparks.getDouble("drag", 0.88),
                        sparks.getDouble("gravity", 0.04),
                        sparks.getDouble("fall-speed", 0.08),
                        (int) Math.max(1, Math.round(sparks.getDouble("lifetime", 4.5) * 20))));
    }
}

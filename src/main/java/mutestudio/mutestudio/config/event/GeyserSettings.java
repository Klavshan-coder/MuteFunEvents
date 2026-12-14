package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.logging.Logger;

public record GeyserSettings(
        Material ventBlock,
        Material activeBlock,
        List<Material> idleBlocks,
        int searchRadius,
        int rewardMin,
        int rewardMax,
        int capacityMin,
        int capacityMax,
        double liftMin,
        double liftMax,
        double spread,
        int steamTicks,
        int itemTicks,
        int coolTicks,
        int cooldownTicks,
        int firstDelayTicks,
        int pauseMin,
        int pauseMax,
        double gapJitter,
        boolean stopWhenEmpty,
        boolean lockUntilDone,
        Specs.ItemTrail trail,
        ParticleSpec steam,
        ParticleSpec lava,
        ParticleSpec burst,
        SoundSpec ejectSound,
        SoundSpec spoutSound,
        SoundSpec bubbleSound,
        int bubbleChance,
        boolean finaleEnabled,
        int finaleDelayTicks,
        List<SoundSpec> finaleSounds,
        List<ParticleSpec> finaleParticles) implements EventExtras {

    public static GeyserSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "geyser");
        ConfigurationSection reward = Sections.child(section, "reward");
        ConfigurationSection capacity = Sections.child(section, "capacity");
        ConfigurationSection ejection = Sections.child(section, "ejection");
        ConfigurationSection timings = Sections.child(section, "timings");
        ConfigurationSection pause = Sections.child(section, "pause");
        ConfigurationSection particles = Sections.child(section, "particles");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        ConfigurationSection finale = Sections.child(section, "finale");
        int rewardMin = Math.max(1, reward.getInt("min", 1));
        int capacityMin = Math.max(1, capacity.getInt("min", 14));
        int pauseMin = Math.max(1, pause.getInt("min", 3));
        return new GeyserSettings(
                Parsers.material(section.getString("vent-block"), Material.BEDROCK, logger, "geyser.vent-block"),
                Parsers.material(section.getString("active-block"), Material.MAGMA_BLOCK, logger, "geyser.active-block"),
                Parsers.materialList(section.getStringList("idle-blocks"), logger, "geyser.idle-blocks"),
                Math.max(0, section.getInt("search-radius", 20)),
                rewardMin,
                Math.max(rewardMin, reward.getInt("max", 3)),
                capacityMin,
                Math.max(capacityMin, capacity.getInt("max", 19)),
                ejection.getDouble("lift-min", 0.28),
                ejection.getDouble("lift-max", 0.3),
                ejection.getDouble("spread", 0.1),
                ticks(timings.getDouble("steam", 3)),
                ticks(timings.getDouble("item", 1.9)),
                ticks(timings.getDouble("cool", 6.5)),
                ticks(timings.getDouble("cooldown", 2)),
                ticks(timings.getDouble("first-delay", 3.2)),
                pauseMin,
                Math.max(pauseMin, pause.getInt("max", 16)),
                Math.max(0, Math.min(1, pause.getDouble("jitter", 0.8))),
                section.getBoolean("stop-when-empty", true),
                section.getBoolean("lock-until-done", true),
                Specs.trail(Sections.child(section, "item-trail"), logger),
                Specs.particle(particles, "steam", logger),
                Specs.particle(particles, "lava", logger),
                Specs.particle(particles, "burst", logger),
                Parsers.soundSpec(sounds, "eject", logger),
                Parsers.soundSpec(sounds, "spout", logger),
                Parsers.soundSpec(sounds, "bubble", logger),
                Math.max(0, sounds.getInt("bubble-chance", 25)),
                finale.getBoolean("enabled", true),
                ticks(finale.getDouble("delay", 0.15)),
                Parsers.soundSpecs(finale, "sounds", logger),
                Specs.particles(Sections.child(finale, "particles"), logger));
    }

    private static int ticks(double seconds) {
        return (int) Math.max(1, Math.round(seconds * 20));
    }
}

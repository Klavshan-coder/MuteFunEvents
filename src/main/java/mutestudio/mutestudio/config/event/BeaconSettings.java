package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.logging.Logger;

public record BeaconSettings(
        int payoutInterval,
        double payoutAmount,
        int payoutRadius,
        String payoutMessage,
        Specs.SkipRules ignore,
        boolean leaderboardEnabled,
        int leaderboardSize,
        String leaderboardHeader,
        String leaderboardLine,
        Material coreBlock,
        int auraIntervalTicks,
        int auraRadius,
        double ringRadius,
        int ringPoints,
        double ringHeight,
        ParticleSpec ringParticle,
        List<Specs.EffectSpec> auraEffects,
        SoundSpec auraSound,
        double auraSoundHeight,
        List<ParticleSpec> finale) implements EventExtras {

    private static final int DEFAULT_INTERVAL = 3;
    private static final double DEFAULT_AMOUNT = 1500;
    private static final int DEFAULT_RADIUS = 15;
    private static final int DEFAULT_LEADERBOARD = 5;
    private static final int DEFAULT_AURA_TICKS = 21;
    private static final int DEFAULT_RING_POINTS = 16;

    public static BeaconSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection payout = Sections.child(root, "payout");
        ConfigurationSection leaderboard = Sections.child(payout, "leaderboard");
        ConfigurationSection aura = Sections.child(root, "aura");
        ConfigurationSection ring = Sections.child(aura, "ring");
        return new BeaconSettings(
                Math.max(1, payout.getInt("interval", DEFAULT_INTERVAL)),
                Math.max(0, payout.getDouble("amount", DEFAULT_AMOUNT)),
                Math.max(1, payout.getInt("radius", DEFAULT_RADIUS)),
                payout.getString("message", ""),
                Specs.skip(Sections.child(payout, "ignore")),
                leaderboard.getBoolean("enabled", true),
                Math.max(1, leaderboard.getInt("size", DEFAULT_LEADERBOARD)),
                leaderboard.getString("header", ""),
                leaderboard.getString("line", ""),
                Parsers.material(aura.getString("core-block"), Material.BEDROCK, logger, "aura.core-block"),
                Math.max(1, aura.getInt("interval-ticks", DEFAULT_AURA_TICKS)),
                Math.max(1, aura.getInt("radius", DEFAULT_RADIUS)),
                ring.getDouble("radius", 1),
                Math.max(1, ring.getInt("points", DEFAULT_RING_POINTS)),
                ring.getDouble("height", -1.5),
                Specs.particle(ring, "particle", logger),
                Specs.effects(Sections.child(aura, "effects"), logger),
                Parsers.soundSpec(aura, "sound", logger),
                aura.getDouble("sound-height", -3.5),
                Specs.particles(Sections.child(root, "finale"), logger));
    }
}

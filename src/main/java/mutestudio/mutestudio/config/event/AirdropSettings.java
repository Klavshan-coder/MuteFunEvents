package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.logging.Logger;

public record AirdropSettings(
        Specs.ItemSpec item,
        int fallTicks,
        int fallHeight,
        Material crateBlock,
        int coolSeconds,
        Specs.ItemSpec coolingItem,
        ParticleSpec signalParticle,
        ParticleSpec landingParticle,
        Material debrisBlock,
        int debrisCount,
        double debrisSpread,
        SoundSpec calledSound,
        SoundSpec landingSound,
        SoundSpec itemAddSound,
        int litDelayTicks,
        int throwDelayTicks,
        int fallLeadSeconds,
        int itemAddSeconds) implements EventExtras {

    private static final int MIN_FALL_TICKS = 10;
    private static final int DEFAULT_FALL_TICKS = 105;
    private static final int MIN_FALL_HEIGHT = 5;
    private static final int DEFAULT_FALL_HEIGHT = 39;
    private static final int DEFAULT_COOL_SECONDS = 20;
    private static final int DEFAULT_DEBRIS = 15;

    public static AirdropSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "airdrop");
        ConfigurationSection fall = Sections.child(section, "fall");
        ConfigurationSection cooling = Sections.child(section, "cooling-item");
        ConfigurationSection particles = Sections.child(section, "particles");
        ConfigurationSection debris = Sections.child(section, "debris");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        ConfigurationSection timings = Sections.child(section, "timings");
        return new AirdropSettings(
                Specs.item(Sections.child(root, "item"), Material.REDSTONE_TORCH, logger),
                Math.max(MIN_FALL_TICKS, fall.getInt("ticks", DEFAULT_FALL_TICKS)),
                Math.max(MIN_FALL_HEIGHT, fall.getInt("height", DEFAULT_FALL_HEIGHT)),
                Parsers.material(section.getString("crate"), Material.BARREL, logger, "airdrop.crate"),
                Math.max(0, section.getInt("cooldown-seconds", DEFAULT_COOL_SECONDS)),
                new Specs.ItemSpec(Parsers.material(cooling.getString("material"), Material.BLAZE_POWDER, logger, "airdrop.cooling-item"),
                        false, cooling.getString("name", ""), List.copyOf(cooling.getStringList("lore"))),
                Specs.particle(particles, "signal", logger),
                Specs.particle(particles, "landing", logger),
                Parsers.material(debris.getString("block"), Material.PODZOL, logger, "airdrop.debris.block"),
                Math.max(0, debris.getInt("count", DEFAULT_DEBRIS)),
                Math.max(0, debris.getDouble("spread", 1.4)),
                Parsers.soundSpec(sounds, "called", logger),
                Parsers.soundSpec(sounds, "landing", logger),
                Parsers.soundSpec(sounds, "item-add", logger),
                (int) Math.round(Math.max(0, timings.getDouble("lit-delay", 1)) * 20),
                (int) Math.round(Math.max(0, timings.getDouble("throw-delay", 3)) * 20),
                Math.max(0, timings.getInt("fall-seconds", 5)),
                Math.max(0, timings.getInt("item-add", 10)));
    }
}

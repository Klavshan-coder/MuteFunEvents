package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public record AltarSettings(
        Specs.ItemSpec item,
        Material fallbackBlock,
        int mobCount,
        int spawnSeconds,
        List<MobSpec> mobs,
        double moneyMin,
        double moneyMax,
        String moneyMessage,
        double dropChance,
        ParticleSpec spawnParticle,
        ParticleSpec finishParticle,
        boolean debrisEnabled,
        Material debrisBlock,
        int debrisCount,
        SoundSpec placeSound,
        SoundSpec finishSound,
        ParticleSpec flyParticle,
        ParticleSpec landParticle,
        double flyHeight,
        int flyUpTicks,
        int flySideTicks,
        int ambientChance,
        int placeSeconds,
        int stopSeconds,
        int noMobsTimeout,
        double debrisPower,
        double debrisSpread,
        double debrisUpMin,
        double debrisUpMax) implements EventExtras {

    private static final int DEFAULT_MOB_COUNT = 30;
    private static final int DEFAULT_SPAWN_SECONDS = 10;
    private static final double DEFAULT_HEALTH = 40;
    private static final double DEFAULT_DAMAGE = 6;
    private static final double DEFAULT_DROP_CHANCE = 50;
    private static final int DEFAULT_DEBRIS = 60;

    public record MobSpec(EntityType type, double health, double damage, String name) {
    }

    public static AltarSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "altar");
        ConfigurationSection waves = Sections.child(section, "mobs");
        ConfigurationSection reward = Sections.child(section, "reward");
        ConfigurationSection particles = Sections.child(section, "particles");
        ConfigurationSection debris = Sections.child(section, "debris");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        ConfigurationSection flight = Sections.child(waves, "flight");
        ConfigurationSection timings = Sections.child(section, "timings");
        List<MobSpec> mobs = new ArrayList<>();
        for (Map<?, ?> raw : waves.getMapList("list")) {
            try {
                mobs.add(new MobSpec(EntityType.valueOf(String.valueOf(raw.get("type")).toUpperCase(Locale.ROOT)),
                        number(raw.get("health"), DEFAULT_HEALTH), number(raw.get("damage"), DEFAULT_DAMAGE),
                        raw.containsKey("name") ? String.valueOf(raw.get("name")) : ""));
            } catch (IllegalArgumentException exception) {
                logger.warning("Неизвестный моб алтаря: " + raw.get("type"));
            }
        }
        double moneyMin = Math.max(0, reward.getDouble("money-min", 0));
        return new AltarSettings(
                Specs.item(Sections.child(root, "item"), Material.END_PORTAL_FRAME, logger),
                Parsers.material(section.getString("fallback-block"), Material.POLISHED_BLACKSTONE_BRICKS, logger, "altar.fallback-block"),
                Math.max(1, waves.getInt("count", DEFAULT_MOB_COUNT)),
                Math.max(1, waves.getInt("spawn-seconds", DEFAULT_SPAWN_SECONDS)),
                List.copyOf(mobs),
                moneyMin,
                Math.max(moneyMin, reward.getDouble("money-max", moneyMin)),
                reward.getString("message", ""),
                Math.max(0, reward.getDouble("drop-chance", DEFAULT_DROP_CHANCE)),
                Specs.particle(particles, "spawn", logger),
                Specs.particle(particles, "finish", logger),
                debris.getBoolean("enabled", true),
                Parsers.material(debris.getString("block"), Material.POLISHED_BLACKSTONE_BRICKS, logger, "altar.debris.block"),
                Math.max(0, debris.getInt("count", DEFAULT_DEBRIS)),
                Parsers.soundSpec(sounds, "place", logger),
                Parsers.soundSpec(sounds, "finish", logger),
                Specs.particle(particles, "fly", logger),
                Specs.particle(particles, "land", logger),
                Math.max(0, flight.getDouble("height", 3.0)),
                Math.max(1, flight.getInt("up-ticks", 15)),
                Math.max(1, flight.getInt("side-ticks", 20)),
                Math.max(0, Math.min(100, waves.getInt("ambient-chance", 7))),
                Math.max(0, timings.getInt("place", 5)),
                Math.max(0, timings.getInt("stop-animation", 5)),
                Math.max(1, timings.getInt("no-mobs-timeout", 30)),
                debris.getDouble("power", 1.3),
                debris.getDouble("spread", 1.0),
                debris.getDouble("lift-min", 0.2),
                debris.getDouble("lift-max", 1.4));
    }

    private static double number(Object raw, double fallback) {
        return raw instanceof Number number ? number.doubleValue() : fallback;
    }
}

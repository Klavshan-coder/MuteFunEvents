package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

public final class Specs {

    private static final int DEFAULT_EFFECT_SECONDS = 4;
    private static final int DEFAULT_RING_POINTS = 26;
    private static final int DEFAULT_SPINNER_POINTS = 4;
    private static final double DEFAULT_SPIN = 4.5;
    private static final double DEFAULT_ROTATION = 4;
    private static final int DEFAULT_TRAIL_SECONDS = 60;
    private static final Vector DEFAULT_RING_OFFSET = new Vector(0.5, 0.1, 0.5);

    private Specs() {
    }

    public record ItemSpec(Material material, boolean glow, String name, List<String> lore) {
    }

    public record SkipRules(boolean nonSurvival, boolean flying, boolean allowFlight, boolean invulnerable, boolean vanished) {
    }

    public record EffectSpec(PotionEffectType type, int seconds, int amplifier) {
    }

    public record CircleParticles(Vector offset, double radius, int points, double rotationSpeed,
                                  ParticleSpec first, int firstPoints, double firstRotate,
                                  ParticleSpec second, int secondPoints) {
    }

    public record ItemTrail(boolean enabled, ParticleSpec particle, int periodTicks, int maxSeconds, boolean stopOnGround,
                            boolean fire, double backOffset) {
    }

    public static ItemSpec item(ConfigurationSection section, Material fallback, Logger logger) {
        return new ItemSpec(Parsers.material(section.getString("material"), fallback, logger, section.getCurrentPath()),
                section.getBoolean("glow", true),
                section.getString("name", ""),
                List.copyOf(section.getStringList("lore")));
    }

    public static SkipRules skip(ConfigurationSection section) {
        return new SkipRules(section.getBoolean("non-survival", true),
                section.getBoolean("flying", false),
                section.getBoolean("allow-flight", false),
                section.getBoolean("invulnerable", false),
                section.getBoolean("vanished", true));
    }

    public static List<EffectSpec> effects(ConfigurationSection section, Logger logger) {
        List<EffectSpec> result = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            Optional<PotionEffectType> type = Parsers.effect(key);
            if (type.isEmpty()) {
                logger.warning("Неизвестный эффект '" + key + "' в " + section.getCurrentPath());
                continue;
            }
            ConfigurationSection child = Sections.child(section, key);
            result.add(new EffectSpec(type.get(), Math.max(1, child.getInt("seconds", DEFAULT_EFFECT_SECONDS)),
                    Math.max(0, child.getInt("level", 1) - 1)));
        }
        return List.copyOf(result);
    }

    public static CircleParticles ring(ConfigurationSection section, Logger logger) {
        ConfigurationSection spinner = Sections.child(section, "spinner");
        ConfigurationSection outline = Sections.child(section, "outline");
        return new CircleParticles(
                Parsers.vector(section, "offset", DEFAULT_RING_OFFSET),
                section.getDouble("radius", 1.0),
                Math.max(1, outline.getInt("points", DEFAULT_RING_POINTS)),
                section.getDouble("rotation", DEFAULT_ROTATION),
                particle(spinner, logger),
                Math.max(1, spinner.getInt("points", DEFAULT_SPINNER_POINTS)),
                spinner.getDouble("spin", DEFAULT_SPIN),
                particle(outline, logger),
                Math.max(1, outline.getInt("points", DEFAULT_RING_POINTS)));
    }

    public static ItemTrail trail(ConfigurationSection section, Logger logger) {
        return new ItemTrail(section.getBoolean("enabled", true),
                particle(section, logger),
                Math.max(1, section.getInt("period-ticks", 1)),
                Math.max(1, section.getInt("max-seconds", DEFAULT_TRAIL_SECONDS)),
                section.getBoolean("stop-on-ground", true),
                section.getBoolean("burning", true),
                section.getDouble("back-offset", 0));
    }

    public static ParticleSpec particle(ConfigurationSection section, Logger logger) {
        return section.contains("type") ? Parsers.particleSpec(section, logger) : null;
    }

    public static ParticleSpec particle(ConfigurationSection parent, String key, Logger logger) {
        return particle(Sections.child(parent, key), logger);
    }

    public static List<ParticleSpec> particles(ConfigurationSection section, Logger logger) {
        List<ParticleSpec> result = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            ParticleSpec spec = particle(section, key, logger);
            if (spec != null) {
                result.add(spec);
            }
        }
        return List.copyOf(result);
    }
}

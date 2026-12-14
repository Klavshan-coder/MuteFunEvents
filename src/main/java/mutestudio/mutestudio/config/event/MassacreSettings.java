package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.BlockPos;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

public record MassacreSettings(
        String arenaWorld,
        Vector arenaPoint,
        String exitWorld,
        Vector exitPoint,
        Specs.ItemSpec soulItem,
        double soulChance,
        double hardSoulChance,
        Map<Tier, String> tierNames,
        int waveInterval,
        int waveMin,
        int waveMax,
        int maxAlive,
        int goalKills,
        String mobName,
        List<MobSpec> mobs,
        Map<Tier, List<BlockPos>> spawnPoints,
        String finishTitle,
        String finishSubtitle,
        String portalClosed,
        List<String> portalInactive,
        List<String> blockedCommands) implements EventExtras {

    public static final String SPAWN_POINTS_PATH = "massacre.spawn-points";

    private static final String SEPARATOR = ";";
    private static final int MOB_PARTS = 4;
    private static final int DEFAULT_INTERVAL = 15;
    private static final int DEFAULT_WAVE_MIN = 10;
    private static final int DEFAULT_WAVE_MAX = 20;
    private static final int DEFAULT_MAX_ALIVE = 60;
    private static final int DEFAULT_GOAL = 400;
    private static final int DEFAULT_HEALTH = 20;
    private static final double DEFAULT_CHANCE = 100;

    public enum Tier {
        EASY,
        HARD;

        public static Optional<Tier> byKey(String raw) {
            for (Tier tier : values()) {
                if (tier.key().equalsIgnoreCase(raw)) {
                    return Optional.of(tier);
                }
            }
            return Optional.empty();
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record MobSpec(EntityType type, Material weapon, int minHealth, int maxHealth, Tier tier) {
    }

    public static MassacreSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "massacre");
        ConfigurationSection arena = Sections.child(section, "arena");
        ConfigurationSection exit = Sections.child(section, "exit");
        ConfigurationSection soul = Sections.child(section, "soul");
        ConfigurationSection waves = Sections.child(section, "waves");
        ConfigurationSection finish = Sections.child(section, "finish");
        ConfigurationSection portal = Sections.child(section, "portal");
        int waveMin = Math.max(1, waves.getInt("min", DEFAULT_WAVE_MIN));
        return new MassacreSettings(
                arena.getString("world", "event"),
                Parsers.triple(arena.getString("position", "0 65 0")),
                exit.getString("world", "spawn"),
                Parsers.triple(exit.getString("position", "0 90 0")),
                Specs.item(soul, Material.SOUL_LANTERN, logger),
                Math.max(0, soul.getDouble("drop-chance", DEFAULT_CHANCE)),
                Math.max(0, soul.getDouble("hard-drop-chance", 100)),
                tierNames(Sections.child(section, "tiers")),
                Math.max(1, waves.getInt("interval", DEFAULT_INTERVAL)),
                waveMin,
                Math.max(waveMin, waves.getInt("max", DEFAULT_WAVE_MAX)),
                Math.max(1, waves.getInt("max-alive", DEFAULT_MAX_ALIVE)),
                Math.max(1, waves.getInt("goal-kills", DEFAULT_GOAL)),
                section.getString("mob-name", "{health}/{max_health}"),
                mobs(section.getStringList("mobs"), logger),
                spawnPoints(Sections.child(section, "spawn-points"), logger),
                finish.getString("title", ""),
                finish.getString("subtitle", ""),
                portal.getString("closed", ""),
                List.copyOf(portal.getStringList("inactive")),
                section.getStringList("blocked-commands").stream().map(command -> command.toLowerCase(Locale.ROOT)).toList());
    }

    private static Map<Tier, String> tierNames(ConfigurationSection section) {
        Map<Tier, String> result = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            result.put(tier, Sections.child(section, tier.key()).getString("name", tier.key()));
        }
        return Map.copyOf(result);
    }

    private static List<MobSpec> mobs(List<String> raw, Logger logger) {
        List<MobSpec> result = new ArrayList<>();
        for (String line : raw) {
            String[] parts = line.split(SEPARATOR);
            if (parts.length < MOB_PARTS) {
                logger.warning("Неверная строка моба резни: " + line);
                continue;
            }
            try {
                EntityType type = EntityType.valueOf(parts[0].trim().toUpperCase(Locale.ROOT));
                Material weapon = Parsers.material(parts[1], Material.AIR, logger, "massacre.mobs");
                int[] health = Parsers.range(parts[2], DEFAULT_HEALTH, DEFAULT_HEALTH);
                Tier tier = Tier.valueOf(parts[3].trim().toUpperCase(Locale.ROOT));
                result.add(new MobSpec(type, weapon, health[0], health[1], tier));
            } catch (IllegalArgumentException exception) {
                logger.warning("Неверная строка моба резни: " + line);
            }
        }
        return List.copyOf(result);
    }

    private static Map<Tier, List<BlockPos>> spawnPoints(ConfigurationSection section, Logger logger) {
        Map<Tier, List<BlockPos>> result = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            List<BlockPos> points = new ArrayList<>();
            for (String raw : section.getStringList(tier.key())) {
                Optional<BlockPos> pos = BlockPos.parse(raw);
                if (pos.isPresent()) {
                    points.add(pos.get());
                } else {
                    logger.warning("Неверная точка резни: " + raw);
                }
            }
            result.put(tier, List.copyOf(points));
        }
        return Map.copyOf(result);
    }
}

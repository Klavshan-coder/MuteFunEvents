package mutestudio.mutestudio.config;

import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.model.SoundSpec;
import mutestudio.mutestudio.model.Stage;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;

public record EventSettings(
        EventType type,
        boolean enabled,
        String name,
        String chestTitle,
        int radius,
        boolean gps,
        boolean teleport,
        boolean closeChests,
        boolean listed,
        Times times,
        Bossbar bossbar,
        SoundSpec spawnSound,
        Hologram hologram,
        Map<String, List<String>> broadcasts,
        Map<Stage, List<String>> status,
        Map<String, String> placementMessages,
        Boolean realItems,
        Placement placement) {

    public static final String BROADCAST_ANNOUNCE = "announce";
    public static final String BROADCAST_SPAWN = "spawn";

    private static final String FIXED_MODE = "fixed";
    private static final int DEFAULT_RADIUS = 50;
    private static final int DEFAULT_ACTIVE = 60;
    private static final int DEFAULT_COUNTDOWN_SECONDS = 5;
    private static final int DEFAULT_SEARCH_RADIUS = 2500;
    private static final int DEFAULT_MIN_Y = 30;
    private static final int DEFAULT_MAX_Y = 120;
    private static final int DEFAULT_FIXED_Y = 80;
    private static final int DEFAULT_CLEAR_ABOVE = 20;
    private static final int DEFAULT_ZONE_RADIUS = 25;
    private static final double DEFAULT_SPACING = 0.25;
    private static final Vector DEFAULT_HOLOGRAM_OFFSET = new Vector(0.5, 1.5, 0.5);

    public record Times(int announce, int countdown, int active, int cleanup, int warningSeconds, SoundSpec warningSound) {

        public int duration(Stage stage) {
            return switch (stage) {
                case ANNOUNCE -> announce;
                case COUNTDOWN -> countdown;
                case ACTIVE -> active;
                case CLEANUP -> cleanup;
                case REMOVING, FINISHED -> 0;
            };
        }
    }

    public record Bossbar(boolean enabled, Map<Stage, String> titles, BossBar.Overlay overlay, BossBar.Color color) {
    }

    public record Hologram(boolean enabled, Vector offset, double bottom, double spacing, Map<Stage, List<String>> lines) {
    }

    public record Placement(boolean random, String world, int radius, int minY, int maxY, String fixedWorld,
                            int fixedX, int fixedY, int fixedZ, String schematic, Vector offset,
                            boolean pasteAir, int clearAbove, Set<Material> chestBlocks, Set<Material> blockedSurfaces,
                            Set<Biome> blockedBiomes, Set<Biome> allowedBiomes, Map<String, String> regionFlags,
                            Map<String, String> zoneFlags, Terrain terrain) {

        public String poolKey() {
            return world + ":" + radius + ":" + minY + ":" + maxY + ":" + Integer.toHexString(Objects.hash(terrain,
                    blockedSurfaces, blockedBiomes, allowedBiomes));
        }
    }

    public record Terrain(boolean floorCheck, int floorRadius, int floorStep, boolean airCheck, int airRadius,
                          int airHeight, int airStep, int flatRadius, int maxHeightDiff, int candidates, int fillBelow,
                          boolean clearInterior) {
    }

    public static EventSettings parse(EventType type, YamlConfiguration config, Logger logger) {
        String context = type.file();
        String name = config.getString("name", type.key());
        return new EventSettings(type,
                config.getBoolean("enabled", true),
                name,
                config.getString("chest-title", name),
                Math.max(1, config.getInt("radius", DEFAULT_RADIUS)),
                config.getBoolean("gps", type.scheduled()),
                config.getBoolean("teleport", false),
                config.getBoolean("close-chests", true),
                config.getBoolean("show-in-list", true),
                parseTimes(type, Sections.child(config, "timers"), Sections.child(config, "countdown-sound"), logger, context),
                parseBossbar(Sections.child(config, "bossbar")),
                Parsers.soundSpec(config.getString("spawn-sound"), logger, context + ".spawn-sound"),
                parseHologram(Sections.child(config, "hologram")),
                parseBroadcasts(Sections.child(config, "broadcast")),
                stageLines(Sections.child(config, "status")),
                flags(Sections.child(config, "placement-messages")),
                config.contains("real-items") ? config.getBoolean("real-items") : null,
                parsePlacement(type, config, logger, context));
    }

    private static Times parseTimes(EventType type, ConfigurationSection timers, ConfigurationSection warning,
                                    Logger logger, String context) {
        return new Times(
                !type.placed() ? Math.max(0, timers.getInt("announce", 0)) : 0,
                type == EventType.MASSACRE ? 0 : Math.max(0, timers.getInt("countdown", 0)),
                Math.max(1, timers.getInt("active", DEFAULT_ACTIVE)),
                Math.max(0, timers.getInt("cleanup", 0)),
                Math.max(0, warning.getInt("seconds", DEFAULT_COUNTDOWN_SECONDS)),
                Parsers.soundSpec(warning.getString("sound"), logger, context + ".countdown-sound"));
    }

    private static Bossbar parseBossbar(ConfigurationSection section) {
        Map<Stage, String> titles = new EnumMap<>(Stage.class);
        ConfigurationSection source = Sections.child(section, "titles");
        for (Stage stage : Stage.values()) {
            String title = source.getString(stageKey(stage));
            if (title != null) {
                titles.put(stage, title);
            }
        }
        return new Bossbar(section.getBoolean("enabled", false), Map.copyOf(titles),
                Parsers.bossBarOverlay(section.getString("overlay")),
                Parsers.bossBarColor(section.getString("color")));
    }

    private static Hologram parseHologram(ConfigurationSection section) {
        return new Hologram(section.getBoolean("enabled", false),
                Parsers.vector(section, "offset", DEFAULT_HOLOGRAM_OFFSET),
                section.getDouble("bottom", Double.NaN),
                section.getDouble("spacing", DEFAULT_SPACING),
                stageLines(Sections.child(section, "lines")));
    }

    private static Map<String, List<String>> parseBroadcasts(ConfigurationSection section) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (String key : List.of(BROADCAST_ANNOUNCE, BROADCAST_SPAWN)) {
            List<String> lines = Parsers.lines(section, key);
            if (!lines.isEmpty()) {
                result.put(key, lines);
            }
        }
        return Map.copyOf(result);
    }

    private static Map<Stage, List<String>> stageLines(ConfigurationSection section) {
        Map<Stage, List<String>> result = new EnumMap<>(Stage.class);
        for (Stage stage : Stage.values()) {
            List<String> lines = Parsers.lines(section, stageKey(stage));
            if (!lines.isEmpty()) {
                result.put(stage, lines);
            }
        }
        return Map.copyOf(result);
    }

    private static String stageKey(Stage stage) {
        return stage.name().toLowerCase(Locale.ROOT);
    }

    private static Placement parsePlacement(EventType type, YamlConfiguration config, Logger logger, String context) {
        ConfigurationSection placement = Sections.child(config, "placement");
        ConfigurationSection fixed = Sections.child(placement, "fixed");
        int minY = placement.getInt("min-y", DEFAULT_MIN_Y);
        int maxY = Math.max(minY, placement.getInt("max-y", DEFAULT_MAX_Y));
        String world = placement.getString("world", type.scheduled() ? "world" : "");
        int radius = type.scheduled() ? placement.getInt("radius", DEFAULT_SEARCH_RADIUS) : placement.getInt("zone-radius", DEFAULT_ZONE_RADIUS);
        return new Placement(
                !FIXED_MODE.equalsIgnoreCase(placement.getString("mode", "random")),
                world,
                Math.max(1, radius),
                minY,
                maxY,
                fixed.getString("world", world),
                fixed.getInt("x", 0),
                fixed.getInt("y", DEFAULT_FIXED_Y),
                fixed.getInt("z", 0),
                placement.getString("schematic", ""),
                Parsers.vector(placement, "offset", new Vector()),
                placement.getBoolean("paste-air", true),
                Math.max(0, placement.getInt("clear-above", type.scheduled() ? DEFAULT_CLEAR_ABOVE : 0)),
                Parsers.materials(placement.getStringList("chest-blocks"), logger, context + ".chest-blocks"),
                Parsers.materials(placement.getStringList("blocked-surfaces"), logger, context + ".blocked-surfaces"),
                Parsers.biomes(placement.getStringList("blocked-biomes"), logger, context + ".blocked-biomes"),
                Parsers.biomes(placement.getStringList("allowed-biomes"), logger, context + ".allowed-biomes"),
                flags(Sections.child(config, "region-flags")),
                flags(Sections.child(config, "zone-flags")),
                parseTerrain(Sections.child(placement, "terrain")));
    }

    private static Terrain parseTerrain(ConfigurationSection section) {
        ConfigurationSection floor = Sections.child(section, "floor-check");
        ConfigurationSection air = Sections.child(section, "air-check");
        return new Terrain(
                floor.getBoolean("enabled", false),
                Math.max(0, floor.getInt("radius", 4)),
                Math.max(1, floor.getInt("step", 3)),
                air.getBoolean("enabled", false),
                Math.max(0, air.getInt("radius", 5)),
                Math.max(1, air.getInt("height", 4)),
                Math.max(1, air.getInt("step", 2)),
                Math.max(0, section.getInt("flat-radius", 0)),
                Math.max(0, section.getInt("max-height-diff", 0)),
                Math.max(1, section.getInt("candidates", 1)),
                Math.max(0, section.getInt("fill-below", 0)),
                section.getBoolean("clear-interior", false));
    }

    private static Map<String, String> flags(ConfigurationSection section) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            result.put(key, String.valueOf(section.get(key)));
        }
        return Map.copyOf(result);
    }
}

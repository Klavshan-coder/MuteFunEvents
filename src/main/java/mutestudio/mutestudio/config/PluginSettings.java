package mutestudio.mutestudio.config;

import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.SoundSpec;
import mutestudio.mutestudio.model.Theme;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public record PluginSettings(
        Schedule schedule,
        SpawnSearch spawnSearch,
        ChestSettings chest,
        VoteSettings vote,
        Permissions permissions,
        Map<String, Rarity> rarities,
        RestoreEffects restoreEffects,
        Theme theme,
        Decoys decoys,
        GpsSettings gps,
        TeleportSettings teleport,
        boolean resourcePack) {

    public static final String DEFAULT_RARITY = "common";
    public static final String RANDOM_RARITY = "random";

    private static final int ROW = 9;
    private static final int MAX_ROWS = 6;
    private static final int DEFAULT_VOTE_CHANCE = 20;
    private static final int DEFAULT_VOTE_DURATION = 60;
    private static final int MIN_VOTE_DURATION = 5;
    private static final int DEFAULT_POOL = 6;
    private static final int DEFAULT_REFILL_TICKS = 200;
    private static final int MIN_REFILL_TICKS = 20;
    private static final int DEFAULT_ATTEMPTS = 4;
    private static final int DEFAULT_HISTORY = 20;
    private static final int DEFAULT_MIN_DISTANCE = 256;
    private static final int DEFAULT_MIN_ITEMS = 30;
    private static final int DEFAULT_MAX_ITEMS = 50;
    private static final int DEFAULT_TAKE_COOLDOWN = 10;
    private static final int DEFAULT_FILL_STEP = 2;
    private static final int DEFAULT_UNDO_BLOCKS = 80;
    private static final int DEFAULT_UNDO_PARTICLES = 8;
    private static final double DEFAULT_UNDO_SPREAD = 0.2;
    private static final double DEFAULT_UNDO_VOLUME = 0.05;
    private static final double DEFAULT_UNDO_PITCH = 1.2;
    private static final int DEFAULT_UNDO_SOUND_EVERY = 2;
    private static final int DEFAULT_DECOYS = 3;
    private static final int DEFAULT_TELEPORT_MIN = 30;
    private static final int DEFAULT_TELEPORT_MAX = 60;
    private static final int DEFAULT_TELEPORT_COOLDOWN = 60;

    public record Schedule(boolean enabled, ZoneId zone, List<LocalTime> times, int eventChance, int voteChance) {
    }

    public record SpawnSearch(int poolSize, int poolPeriodTicks, int attemptsPerRun, int recentLimit, int recentMinDistance,
                              long fillMillis, long syncMillis, int clusterSize, int clusterPoints, int waterMargin,
                              int ringMargin, int ringPoints, double spreadFactor, double relaxFactor, int defaultReach) {
    }

    public record ChestSettings(int size, int minItems, int maxItems, int takeDelayTicks, SoundSpec openSound,
                                SoundSpec lockedSound, SoundSpec takeSound, boolean realItems, int fillPerStep,
                                int fillPeriodTicks) {

        public ChestSettings withRealItems(boolean value) {
            return new ChestSettings(size, minItems, maxItems, takeDelayTicks, openSound, lockedSound, takeSound, value,
                    fillPerStep, fillPeriodTicks);
        }
    }

    public record VoteSettings(boolean enabled, int duration, String chosenStatus, String emptyStatus,
                               String chosenColor, String defaultColor) {
    }

    public record Permissions(String use, String admin) {
    }

    public record RestoreEffects(boolean enabled, int maxBlocks, int particleAmount, double particleSpread,
                              float volume, float pitch, int soundEvery) {
    }

    public record Decoys(boolean enabled, List<Material> types, List<String> names, int maxPerChest) {
    }

    public record GpsSettings(boolean enabled, String command) {
    }

    public record TeleportSettings(boolean enabled, int minDistance, int maxDistance, int cooldownSeconds) {
    }

    public Rarity rarity(String id) {
        Rarity rarity = rarities.get(id);
        return rarity != null ? rarity : rarities.getOrDefault(DEFAULT_RARITY, new Rarity(DEFAULT_RARITY, id, 0, ""));
    }

    public static PluginSettings parse(YamlConfiguration config, Logger logger) {
        ConfigurationSection vote = Sections.child(config, "vote");
        ConfigurationSection chosen = Sections.child(vote, "chosen");
        ConfigurationSection idle = Sections.child(vote, "idle");
        ConfigurationSection permissions = Sections.child(config, "permissions");
        ConfigurationSection gps = Sections.child(config, "gps");
        ConfigurationSection teleport = Sections.child(config, "teleport");
        ConfigurationSection chests = Sections.child(config, "chests");
        return new PluginSettings(
                parseSchedule(Sections.child(config, "schedule"), logger),
                parseSpawnSearch(Sections.child(config, "spawn-search")),
                parseChest(chests, logger),
                new VoteSettings(vote.getBoolean("enabled", true),
                        Math.max(MIN_VOTE_DURATION, vote.getInt("duration", DEFAULT_VOTE_DURATION)),
                        chosen.getString("status", ""),
                        idle.getString("status", ""),
                        chosen.getString("color", ""),
                        idle.getString("color", "")),
                new Permissions(permissions.getString("use", "mutefunevents.use"), permissions.getString("admin", "mutefunevents.admin")),
                parseRarities(Sections.child(config, "rarities")),
                parseRestoreEffects(Sections.child(config, "restore-effects")),
                parseTheme(Sections.child(config, "theme-fallback")),
                parseDecoys(Sections.child(chests, "decoys"), logger),
                new GpsSettings(gps.getBoolean("enabled", true), gps.getString("command", "")),
                new TeleportSettings(teleport.getBoolean("enabled", true),
                        Math.max(0, teleport.getInt("min-distance", DEFAULT_TELEPORT_MIN)),
                        Math.max(1, teleport.getInt("max-distance", DEFAULT_TELEPORT_MAX)),
                        Math.max(0, teleport.getInt("cooldown", DEFAULT_TELEPORT_COOLDOWN))),
                Sections.child(config, "menus").getBoolean("resource-pack", false));
    }

    private static Schedule parseSchedule(ConfigurationSection section, Logger logger) {
        ZoneId zone;
        try {
            zone = ZoneId.of(section.getString("timezone", "Europe/Moscow"));
        } catch (DateTimeException exception) {
            logger.warning("Неверный часовой пояс schedule.timezone, используется системный");
            zone = ZoneId.systemDefault();
        }
        List<LocalTime> times = new ArrayList<>();
        for (String raw : section.getStringList("times")) {
            try {
                times.add(LocalTime.parse(raw.trim()));
            } catch (DateTimeParseException exception) {
                logger.warning("Неверное время '" + raw + "' в schedule.times, нужен формат ЧЧ:ММ");
            }
        }
        times.sort(LocalTime::compareTo);
        int voteChance = Math.max(0, section.getInt("vote-chance", DEFAULT_VOTE_CHANCE));
        int eventChance = Math.max(0, section.getInt("event-chance", 100 - Math.min(100, voteChance)));
        return new Schedule(section.getBoolean("enabled", true), zone, List.copyOf(times), eventChance, voteChance);
    }

    private static SpawnSearch parseSpawnSearch(ConfigurationSection section) {
        return new SpawnSearch(
                Math.max(1, section.getInt("pool-size", DEFAULT_POOL)),
                Math.max(MIN_REFILL_TICKS, section.getInt("refill-ticks", DEFAULT_REFILL_TICKS)),
                Math.max(1, section.getInt("attempts", DEFAULT_ATTEMPTS)),
                Math.max(0, section.getInt("history", DEFAULT_HISTORY)),
                Math.max(0, section.getInt("min-distance", DEFAULT_MIN_DISTANCE)),
                Math.max(1, section.getLong("fill-millis", 3000)),
                Math.max(1, section.getLong("sync-millis", 1500)),
                Math.max(1, section.getInt("cluster-size", 128)),
                Math.max(1, section.getInt("cluster-points", 24)),
                Math.max(0, section.getInt("water-margin", 2)),
                Math.max(0, section.getInt("ring-margin", 6)),
                Math.max(1, section.getInt("ring-points", 16)),
                Math.max(0, section.getDouble("spread-factor", 2)),
                Math.max(1, section.getDouble("relax-factor", 3)),
                Math.max(1, section.getInt("default-reach", 16)));
    }

    private static ChestSettings parseChest(ConfigurationSection section, Logger logger) {
        int size = Math.max(1, Math.min(MAX_ROWS, section.getInt("rows", MAX_ROWS))) * ROW;
        ConfigurationSection items = Sections.child(section, "items");
        ConfigurationSection fill = Sections.child(section, "fill");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        int min = Math.max(0, Math.min(size, items.getInt("min", DEFAULT_MIN_ITEMS)));
        int max = Math.max(min, Math.min(size, items.getInt("max", DEFAULT_MAX_ITEMS)));
        return new ChestSettings(size, min, max,
                Math.max(0, section.getInt("take-cooldown-ticks", DEFAULT_TAKE_COOLDOWN)),
                Parsers.soundSpec(sounds, "open", logger),
                Parsers.soundSpec(sounds, "locked", logger),
                Parsers.soundSpec(sounds, "take", logger),
                section.getBoolean("real-items", false),
                Math.max(1, fill.getInt("per-step", DEFAULT_FILL_STEP)),
                Math.max(1, fill.getInt("period-ticks", 1)));
    }

    private static Map<String, Rarity> parseRarities(ConfigurationSection section) {
        Map<String, Rarity> result = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            ConfigurationSection child = Sections.child(section, key);
            String id = key.toLowerCase(Locale.ROOT);
            result.put(id, new Rarity(id, child.getString("name", key), Math.max(0, child.getInt("weight", 0)), child.getString("stars", "")));
        }
        result.putIfAbsent(DEFAULT_RARITY, new Rarity(DEFAULT_RARITY, DEFAULT_RARITY, 0, ""));
        return Map.copyOf(result);
    }

    private static RestoreEffects parseRestoreEffects(ConfigurationSection section) {
        return new RestoreEffects(section.getBoolean("enabled", true),
                Math.max(0, section.getInt("max-blocks", DEFAULT_UNDO_BLOCKS)),
                Math.max(0, section.getInt("particles", DEFAULT_UNDO_PARTICLES)),
                section.getDouble("spread", DEFAULT_UNDO_SPREAD),
                (float) section.getDouble("volume", DEFAULT_UNDO_VOLUME),
                (float) section.getDouble("pitch", DEFAULT_UNDO_PITCH),
                Math.max(1, section.getInt("sound-every", DEFAULT_UNDO_SOUND_EVERY)));
    }

    private static Theme parseTheme(ConfigurationSection section) {
        Map<String, String> colors = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            String value = section.getString(key);
            if (value != null) {
                colors.put(key.toLowerCase(Locale.ROOT), value.trim());
            }
        }
        return new Theme(colors);
    }

    private static Decoys parseDecoys(ConfigurationSection section, Logger logger) {
        return new Decoys(section.getBoolean("enabled", true),
                Parsers.materialList(section.getStringList("materials"), logger, "chests.decoys.materials"),
                List.copyOf(section.getStringList("names")),
                Math.max(0, section.getInt("max", DEFAULT_DECOYS)));
    }
}

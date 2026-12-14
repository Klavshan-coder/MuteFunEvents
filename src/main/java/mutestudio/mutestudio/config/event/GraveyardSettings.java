package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

public record GraveyardSettings(
        int intervalTicks,
        int maxAlive,
        int spawnRadius,
        double health,
        double eliteMultiplier,
        int eliteChance,
        List<EntityType> types,
        String name,
        String eliteName,
        List<Drop> drops,
        List<Specs.EffectSpec> curses,
        int curseChance,
        String curseTitle,
        String curseSubtitle,
        SoundSpec spawnSound,
        SoundSpec curseSound,
        Set<Material> graveBlocks,
        int doorStepTicks,
        List<Drop> flowerDrops,
        int growPerStep,
        int growStepTicks,
        int pulseTicks,
        int regrowChance,
        SoundSpec graveSound,
        SoundSpec doorSound) implements EventExtras {

    private static final String LOOT_DROP = "loot";
    private static final int DEFAULT_INTERVAL = 40;
    private static final int DEFAULT_MAX_ALIVE = 24;
    private static final int DEFAULT_SPAWN_RADIUS = 14;
    private static final double DEFAULT_HEALTH = 60;
    private static final double DEFAULT_ELITE_MULTIPLIER = 2;
    private static final int DEFAULT_ELITE_CHANCE = 15;
    private static final int DEFAULT_CURSE_CHANCE = 30;

    public record Drop(boolean loot, Material material, double chance, int min, int max) {
    }

    public static GraveyardSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "graveyard");
        ConfigurationSection undead = Sections.child(section, "undead");
        ConfigurationSection elite = Sections.child(undead, "elite");
        ConfigurationSection flowers = Sections.child(section, "flowers");
        ConfigurationSection curse = Sections.child(flowers, "curse");
        ConfigurationSection doors = Sections.child(section, "doors");
        ConfigurationSection pulse = Sections.child(section, "pulse");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        List<EntityType> types = new ArrayList<>();
        for (String raw : undead.getStringList("types")) {
            try {
                types.add(EntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                logger.warning("Неизвестный моб кладбища: " + raw);
            }
        }
        return new GraveyardSettings(
                Math.max(1, undead.getInt("interval-ticks", DEFAULT_INTERVAL)),
                Math.max(1, undead.getInt("max-alive", DEFAULT_MAX_ALIVE)),
                Math.max(1, undead.getInt("spawn-radius", DEFAULT_SPAWN_RADIUS)),
                Math.max(1, undead.getDouble("health", DEFAULT_HEALTH)),
                Math.max(1, elite.getDouble("health-multiplier", DEFAULT_ELITE_MULTIPLIER)),
                Math.max(0, elite.getInt("chance", DEFAULT_ELITE_CHANCE)),
                types.isEmpty() ? List.of(EntityType.ZOMBIE, EntityType.SKELETON) : List.copyOf(types),
                undead.getString("name", ""),
                elite.getString("name", ""),
                drops(undead.getMapList("drops"), logger),
                Specs.effects(Sections.child(curse, "effects"), logger),
                Math.max(0, curse.getInt("chance", DEFAULT_CURSE_CHANCE)),
                curse.getString("title", ""),
                curse.getString("subtitle", ""),
                Parsers.soundSpec(sounds, "spawn", logger),
                Parsers.soundSpec(sounds, "curse", logger),
                Parsers.materials(undead.getStringList("grave-blocks"), logger, "graveyard.undead.grave-blocks"),
                Math.max(1, doors.getInt("step-ticks", 3)),
                drops(flowers.getMapList("drops"), logger),
                Math.max(1, flowers.getInt("grow-per-step", 4)),
                Math.max(1, flowers.getInt("grow-step-ticks", 4)),
                Math.max(1, pulse.getInt("period-ticks", 420)),
                Math.max(0, Math.min(100, pulse.getInt("regrow-chance", 45))),
                Parsers.soundSpec(sounds, "grave", logger),
                Parsers.soundSpec(sounds, "door", logger));
    }

    private static List<Drop> drops(List<Map<?, ?>> raw, Logger logger) {
        List<Drop> drops = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String item = String.valueOf(entry.get("item"));
            boolean loot = LOOT_DROP.equalsIgnoreCase(item);
            Material material = loot ? Material.AIR : Parsers.material(item, Material.BONE, logger, "graveyard.drops");
            int min = number(entry.get("min"), 1);
            drops.add(new Drop(loot, material, number(entry.get("chance"), 0), min, Math.max(min, number(entry.get("max"), min))));
        }
        return List.copyOf(drops);
    }

    private static int number(Object raw, int fallback) {
        if (raw instanceof Number number) {
            return number.intValue();
        }
        try {
            return raw == null ? fallback : Integer.parseInt(String.valueOf(raw));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }
}

package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import mutestudio.mutestudio.model.Stage;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public record MysticChestSettings(
        Specs.ItemSpec item,
        Map<String, Material> rarityMaterials,
        Material chestBlock,
        int appearDelayTicks,
        Map<Stage, Specs.CircleParticles> rings,
        Map<Stage, List<ParticleSpec>> bursts,
        List<SoundSpec> appearSounds,
        SoundSpec openSound,
        SoundSpec vanishSound,
        boolean fireworkEnabled,
        double fireworkHeight,
        int fireworkPower,
        List<FireworkEffect> fireworkEffects) implements EventExtras {

    private static final int TICKS_PER_SECOND = 20;
    private static final String DEFAULT_MATERIAL_KEY = "common";
    private static final double DEFAULT_DELAY = 1.4;
    private static final double DEFAULT_FIREWORK_HEIGHT = 2.5;
    private static final int DEFAULT_FIREWORK_POWER = 2;

    public static MysticChestSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection itemSection = Sections.child(root, "item");
        Map<String, Material> materials = new HashMap<>();
        ConfigurationSection byRarity = Sections.child(itemSection, "materials");
        for (String key : byRarity.getKeys(false)) {
            materials.put(key.toLowerCase(Locale.ROOT), Parsers.material(byRarity.getString(key), Material.CAMPFIRE, logger, "item.materials"));
        }
        ConfigurationSection section = Sections.child(root, "mystic");
        ConfigurationSection rings = Sections.child(section, "rings");
        ConfigurationSection bursts = Sections.child(section, "bursts");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        ConfigurationSection firework = Sections.child(section, "firework");
        Map<Stage, Specs.CircleParticles> ringMap = new EnumMap<>(Stage.class);
        ringMap.put(Stage.COUNTDOWN, Specs.ring(Sections.child(rings, "countdown"), logger));
        ringMap.put(Stage.ACTIVE, Specs.ring(Sections.child(rings, "active"), logger));
        ringMap.put(Stage.CLEANUP, Specs.ring(Sections.child(rings, "cleanup"), logger));
        Map<Stage, List<ParticleSpec>> burstMap = new EnumMap<>(Stage.class);
        burstMap.put(Stage.COUNTDOWN, Specs.particles(Sections.child(bursts, "appear"), logger));
        burstMap.put(Stage.ACTIVE, Specs.particles(Sections.child(bursts, "open"), logger));
        burstMap.put(Stage.CLEANUP, Specs.particles(Sections.child(bursts, "vanish"), logger));
        Specs.ItemSpec item = new Specs.ItemSpec(materials.getOrDefault(DEFAULT_MATERIAL_KEY, Material.CAMPFIRE),
                itemSection.getBoolean("glow", true), itemSection.getString("name", ""), List.copyOf(itemSection.getStringList("lore")));
        return new MysticChestSettings(
                item,
                Map.copyOf(materials),
                Parsers.material(section.getString("chest-block"), Material.ENDER_CHEST, logger, "mystic.chest-block"),
                (int) Math.max(0, Math.round(section.getDouble("appear-delay", DEFAULT_DELAY) * TICKS_PER_SECOND)),
                Map.copyOf(ringMap),
                Map.copyOf(burstMap),
                Parsers.soundSpecs(sounds, "appear", logger),
                Parsers.soundSpec(sounds, "open", logger),
                Parsers.soundSpec(sounds, "vanish", logger),
                firework.getBoolean("enabled", true),
                firework.getDouble("height", DEFAULT_FIREWORK_HEIGHT),
                Math.max(0, firework.getInt("power", DEFAULT_FIREWORK_POWER)),
                fireworkEffects(firework, logger));
    }

    private static List<FireworkEffect> fireworkEffects(ConfigurationSection section, Logger logger) {
        List<FireworkEffect> effects = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("effects")) {
            try {
                FireworkEffect.Builder builder = FireworkEffect.builder()
                        .with(FireworkEffect.Type.valueOf(String.valueOf(raw.get("shape")).toUpperCase(Locale.ROOT)))
                        .trail(Boolean.TRUE.equals(raw.get("trail")))
                        .flicker(Boolean.TRUE.equals(raw.get("flicker")));
                List<Color> colors = colors(raw.get("colors"));
                builder.withColor(colors.isEmpty() ? List.of(Color.RED) : colors);
                builder.withFade(colors(raw.get("fade")));
                effects.add(builder.build());
            } catch (IllegalArgumentException exception) {
                logger.warning("Неверный эффект фейерверка в mystic.firework.effects");
            }
        }
        return List.copyOf(effects);
    }

    private static List<Color> colors(Object raw) {
        List<Color> result = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object value : list) {
                Parsers.color(String.valueOf(value)).ifPresent(result::add);
            }
        }
        return result;
    }
}

package mutestudio.mutestudio.config;

import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

public final class Parsers {

    private static final Map<String, String> PARTICLE_ALIASES = Map.ofEntries(
            Map.entry("EXPLOSION_HUGE", "EXPLOSION_EMITTER"),
            Map.entry("EXPLOSION_LARGE", "EXPLOSION"),
            Map.entry("EXPLOSION_NORMAL", "POOF"),
            Map.entry("SMOKE_NORMAL", "SMOKE"),
            Map.entry("SMOKE_LARGE", "LARGE_SMOKE"),
            Map.entry("SPELL_WITCH", "WITCH"),
            Map.entry("SPELL_MOB", "ENTITY_EFFECT"),
            Map.entry("ITEM_CRACK", "ITEM"),
            Map.entry("BLOCK_CRACK", "BLOCK"),
            Map.entry("REDSTONE", "DUST"),
            Map.entry("FIREWORKS_SPARK", "FIREWORK"),
            Map.entry("VILLAGER_HAPPY", "HAPPY_VILLAGER"),
            Map.entry("DRIP_LAVA", "DRIPPING_LAVA"),
            Map.entry("WATER_SPLASH", "SPLASH"),
            Map.entry("CRIT_MAGIC", "ENCHANTED_HIT"),
            Map.entry("TOTEM", "TOTEM_OF_UNDYING"));

    private static final float DEFAULT_DUST_SIZE = 1.0f;

    private Parsers() {
    }

    public static Optional<Sound> sound(String name) {
        String trimmed = name.trim();
        if (trimmed.contains(":") || trimmed.contains(".")) {
            NamespacedKey key = NamespacedKey.fromString(trimmed.toLowerCase(Locale.ROOT));
            return key == null ? Optional.empty() : Optional.ofNullable(Registry.SOUND_EVENT.get(key));
        }
        try {
            Field field = Sound.class.getField(trimmed.toUpperCase(Locale.ROOT));
            Object value = field.get(null);
            return value instanceof Sound sound ? Optional.of(sound) : Optional.empty();
        } catch (ReflectiveOperationException exception) {
            return Optional.empty();
        }
    }

    public static SoundSpec soundSpec(String raw, Logger logger, String context) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String[] parts = raw.trim().split("\\s+");
        Optional<Sound> sound = sound(parts[0]);
        if (sound.isEmpty()) {
            logger.warning("Неизвестный звук '" + parts[0] + "' в " + context);
            return null;
        }
        float volume = parts.length > 1 ? parseFloat(parts[1], 1f) : 1f;
        float pitch = parts.length > 2 ? parseFloat(parts[2], 1f) : 1f;
        return new SoundSpec(sound.get(), volume, pitch);
    }

    public static SoundSpec soundSpec(ConfigurationSection section, String path, Logger logger) {
        return section == null ? null : soundSpec(section.getString(path), logger, section.getCurrentPath() + "." + path);
    }

    public static List<SoundSpec> soundSpecs(ConfigurationSection section, String path, Logger logger) {
        List<SoundSpec> result = new ArrayList<>();
        if (section == null) {
            return result;
        }
        if (section.isList(path)) {
            for (String raw : section.getStringList(path)) {
                SoundSpec spec = soundSpec(raw, logger, section.getCurrentPath() + "." + path);
                if (spec != null) {
                    result.add(spec);
                }
            }
            return result;
        }
        SoundSpec single = soundSpec(section, path, logger);
        if (single != null) {
            result.add(single);
        }
        return result;
    }

    public static Optional<Particle> particle(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String upper = name.trim().toUpperCase(Locale.ROOT);
        String resolved = PARTICLE_ALIASES.getOrDefault(upper, upper);
        try {
            return Optional.of(Particle.valueOf(resolved));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public static ParticleSpec particleSpec(ConfigurationSection section, Logger logger) {
        if (section == null) {
            return null;
        }
        String name = section.getString("type");
        Optional<Particle> particle = particle(name);
        if (particle.isEmpty()) {
            logger.warning("Неизвестная частица '" + name + "' в " + section.getCurrentPath());
            return null;
        }
        Vector spread = triple(section.getString("spread"));
        return new ParticleSpec(particle.get(),
                section.getInt("count", 1),
                spread.getX(),
                spread.getY(),
                spread.getZ(),
                section.getDouble("speed", 0),
                vector(section, "offset", new Vector()),
                vector(section, "scatter", new Vector()),
                particleData(particle.get(), section));
    }

    public static Vector triple(String raw) {
        if (raw == null || raw.isBlank()) {
            return new Vector();
        }
        String[] parts = raw.trim().split("\\s+");
        try {
            double x = Double.parseDouble(parts[0]);
            double y = parts.length > 1 ? Double.parseDouble(parts[1]) : x;
            double z = parts.length > 2 ? Double.parseDouble(parts[2]) : x;
            return new Vector(x, y, z);
        } catch (NumberFormatException exception) {
            return new Vector();
        }
    }

    public static ParticleSpec particleSpec(ConfigurationSection parent, String path, Logger logger) {
        return parent == null ? null : particleSpec(parent.getConfigurationSection(path), logger);
    }

    private static Object particleData(Particle particle, ConfigurationSection section) {
        Material material = material(section.getString("material")).orElse(Material.STONE);
        Color color = color(section.getString("color")).orElse(Color.RED);
        return defaultData(particle, material, color);
    }

    public static Object defaultData(Particle particle, Material material, Color color) {
        Class<?> type = particle.getDataType();
        if (type == ItemStack.class) {
            return new ItemStack(material.isItem() ? material : Material.STONE);
        }
        if (type == BlockData.class) {
            return (material.isBlock() ? material : Material.STONE).createBlockData();
        }
        if (type == Particle.DustOptions.class) {
            return new Particle.DustOptions(color, DEFAULT_DUST_SIZE);
        }
        if (type == Color.class) {
            return color;
        }
        if (type == Float.class) {
            return 0f;
        }
        if (type == Integer.class) {
            return 0;
        }
        return null;
    }

    public static Optional<Color> color(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String value = raw.trim();
        try {
            if (value.contains(" ")) {
                String[] parts = value.split("\\s+");
                return Optional.of(Color.fromRGB(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
            }
            String hex = value.startsWith("#") ? value.substring(1) : value;
            return Optional.of(Color.fromRGB(Integer.parseInt(hex, 16)));
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException exception) {
            return Optional.empty();
        }
    }

    public static Vector vector(ConfigurationSection parent, String key, Vector fallback) {
        if (parent == null || !parent.contains(key)) {
            return fallback.clone();
        }
        if (parent.isString(key)) {
            return triple(parent.getString(key));
        }
        ConfigurationSection section = parent.getConfigurationSection(key);
        if (section == null) {
            return fallback.clone();
        }
        return new Vector(section.getDouble("x", fallback.getX()), section.getDouble("y", fallback.getY()), section.getDouble("z", fallback.getZ()));
    }

    public static Optional<Material> material(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(Material.matchMaterial(name.trim()));
    }

    public static Material material(String name, Material fallback, Logger logger, String context) {
        Optional<Material> material = material(name);
        if (material.isEmpty() && name != null && !name.isBlank()) {
            logger.warning("Неизвестный материал '" + name + "' в " + context);
        }
        return material.orElse(fallback);
    }

    public static Set<Material> materials(Collection<String> names, Logger logger, String context) {
        Set<Material> result = EnumSet.noneOf(Material.class);
        for (String name : names) {
            Optional<Material> material = material(name);
            if (material.isPresent()) {
                result.add(material.get());
            } else {
                logger.warning("Неизвестный материал '" + name + "' в " + context);
            }
        }
        return result;
    }

    public static List<Material> materialList(Collection<String> names, Logger logger, String context) {
        return List.copyOf(materials(names, logger, context));
    }

    public static Set<Biome> biomes(Collection<String> names, Logger logger, String context) {
        Set<Biome> result = new HashSet<>();
        for (String name : names) {
            NamespacedKey key = NamespacedKey.minecraft(name.trim().toLowerCase(Locale.ROOT));
            Biome biome = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME).get(key);
            if (biome == null) {
                logger.warning("Неизвестный биом '" + name + "' в " + context);
            } else {
                result.add(biome);
            }
        }
        return Set.copyOf(result);
    }

    public static Optional<PotionEffectType> effect(String name) {
        if (name == null) {
            return Optional.empty();
        }
        NamespacedKey key = NamespacedKey.fromString(name.trim().toLowerCase(Locale.ROOT));
        return key == null ? Optional.empty() : Optional.ofNullable(Registry.EFFECT.get(key));
    }

    public static BossBar.Color bossBarColor(String raw) {
        try {
            return BossBar.Color.valueOf(raw == null ? "RED" : raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return BossBar.Color.RED;
        }
    }

    public static BossBar.Overlay bossBarOverlay(String raw) {
        if (raw == null) {
            return BossBar.Overlay.PROGRESS;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "SEGMENTED_6", "NOTCHED_6" -> BossBar.Overlay.NOTCHED_6;
            case "SEGMENTED_10", "NOTCHED_10" -> BossBar.Overlay.NOTCHED_10;
            case "SEGMENTED_12", "NOTCHED_12" -> BossBar.Overlay.NOTCHED_12;
            case "SEGMENTED_20", "NOTCHED_20" -> BossBar.Overlay.NOTCHED_20;
            default -> BossBar.Overlay.PROGRESS;
        };
    }

    public static int[] range(String raw, int fallbackMin, int fallbackMax) {
        if (raw == null) {
            return new int[]{fallbackMin, fallbackMax};
        }
        String[] parts = raw.trim().split("-");
        try {
            int min = Integer.parseInt(parts[0].trim());
            int max = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : min;
            return new int[]{Math.min(min, max), Math.max(min, max)};
        } catch (NumberFormatException exception) {
            return new int[]{fallbackMin, fallbackMax};
        }
    }

    public static List<String> lines(ConfigurationSection section, String path) {
        if (section == null) {
            return List.of();
        }
        if (section.isList(path)) {
            return List.copyOf(section.getStringList(path));
        }
        String single = section.getString(path);
        return single == null || single.isEmpty() ? List.of() : List.of(single);
    }

    private static float parseFloat(String raw, float fallback) {
        try {
            return Float.parseFloat(raw);
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }
}

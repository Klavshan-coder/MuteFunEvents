package mutestudio.mutestudio.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.List;
import java.util.Locale;

public final class Sections {

    private static final String PATH_SEPARATOR = "\\.";

    private Sections() {
    }

    public static String key(ConfigurationSection section, String... aliases) {
        if (section == null) {
            return null;
        }
        for (String alias : aliases) {
            if (section.contains(alias)) {
                return alias;
            }
        }
        for (String alias : aliases) {
            String lower = alias.toLowerCase(Locale.ROOT);
            for (String existing : section.getKeys(false)) {
                if (existing.toLowerCase(Locale.ROOT).equals(lower)) {
                    return existing;
                }
            }
        }
        return null;
    }

    public static ConfigurationSection section(ConfigurationSection parent, String path) {
        ConfigurationSection current = parent;
        for (String part : path.split(PATH_SEPARATOR)) {
            String key = key(current, part);
            current = key == null ? null : current.getConfigurationSection(key);
            if (current == null) {
                return new YamlConfiguration();
            }
        }
        return current;
    }

    public static boolean has(ConfigurationSection section, String... aliases) {
        return key(section, aliases) != null;
    }

    public static List<String> lines(ConfigurationSection section, String... aliases) {
        String key = key(section, aliases);
        return key == null ? List.of() : Parsers.lines(section, key);
    }

    public static ConfigurationSection child(ConfigurationSection section, String... aliases) {
        String key = key(section, aliases);
        ConfigurationSection child = key == null ? null : section.getConfigurationSection(key);
        return child == null ? new YamlConfiguration() : child;
    }
}

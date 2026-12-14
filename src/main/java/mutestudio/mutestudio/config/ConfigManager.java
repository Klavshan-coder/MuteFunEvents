package mutestudio.mutestudio.config;

import mutestudio.mutestudio.config.event.AirdropSettings;
import mutestudio.mutestudio.config.event.AltarSettings;
import mutestudio.mutestudio.config.event.BeaconSettings;
import mutestudio.mutestudio.config.event.DeathChestSettings;
import mutestudio.mutestudio.config.event.EndRewardsSettings;
import mutestudio.mutestudio.config.event.EventExtras;
import mutestudio.mutestudio.config.event.GeyserSettings;
import mutestudio.mutestudio.config.event.GraveyardSettings;
import mutestudio.mutestudio.config.event.MassacreSettings;
import mutestudio.mutestudio.config.event.MeteorSettings;
import mutestudio.mutestudio.config.event.MoneyBeaconSettings;
import mutestudio.mutestudio.config.event.MysticChestSettings;
import mutestudio.mutestudio.config.event.VolcanoSettings;
import mutestudio.mutestudio.model.EventType;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ConfigManager {

    public static final String SETTINGS_FILE = "config.yml";
    public static final String MESSAGES_FILE = "messages.yml";
    public static final String VOTE_MENU_FILE = "menus/vote.yml";
    public static final String SOUL_MENU_FILE = "menus/souls.yml";
    public static final String SOUL_MENU_RP_FILE = "menus/souls-rp.yml";
    public static final String LOOT_FILE = "loot.yml";
    public static final String SCHEMATICS_FOLDER = "schematics";
    public static final String DATA_FOLDER = "data";

    private static final List<String> BUNDLED_SCHEMATICS = List.of(
            "meteor.schem", "beacon.schem", "volcano.schem", "geyser.schem", "graveyard.schem", "altar.schem");

    private final JavaPlugin plugin;
    private final Logger logger;
    private final AtomicReference<Configs> current = new AtomicReference<>();

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    public Configs get() {
        return current.get();
    }

    public void loadInitial() throws InvalidConfigurationException {
        saveDefaults();
        current.set(build());
    }

    public boolean reload() {
        try {
            saveDefaults();
            current.set(build());
            return true;
        } catch (InvalidConfigurationException | RuntimeException exception) {
            logger.log(Level.SEVERE, "Не удалось перезагрузить конфиги, оставлена прошлая рабочая версия", exception);
            return false;
        }
    }

    public File file(String path) {
        return new File(plugin.getDataFolder(), path);
    }

    private void saveDefaults() {
        saveIfMissing(SETTINGS_FILE);
        saveIfMissing(MESSAGES_FILE);
        saveIfMissing(VOTE_MENU_FILE);
        saveIfMissing(SOUL_MENU_FILE);
        saveIfMissing(SOUL_MENU_RP_FILE);
        saveIfMissing(LOOT_FILE);
        for (EventType type : EventType.values()) {
            saveIfMissing(type.file());
        }
        for (String schematic : BUNDLED_SCHEMATICS) {
            saveIfMissing(SCHEMATICS_FOLDER + "/" + schematic);
        }
    }

    private void saveIfMissing(String path) {
        if (!file(path).exists() && plugin.getResource(path) != null) {
            plugin.saveResource(path, false);
        }
    }

    public YamlConfiguration load(String path) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        File target = file(path);
        if (!target.exists()) {
            return config;
        }
        try {
            config.load(target);
        } catch (IOException exception) {
            throw new InvalidConfigurationException("Не удалось прочитать " + path, exception);
        } catch (InvalidConfigurationException exception) {
            throw new InvalidConfigurationException("Ошибка синтаксиса в " + path + ": " + exception.getMessage(), exception);
        }
        return config;
    }

    private Configs build() throws InvalidConfigurationException {
        PluginSettings settings = PluginSettings.parse(load(SETTINGS_FILE), logger);
        Messages messages = Messages.parse(load(MESSAGES_FILE), logger);
        Map<EventType, EventDefinition> events = new EnumMap<>(EventType.class);
        for (EventType type : EventType.values()) {
            YamlConfiguration config = load(type.file());
            events.put(type, new EventDefinition(EventSettings.parse(type, config, logger), extras(type, config)));
        }
        return new Configs(settings, messages, Map.copyOf(events),
                MenuSettings.parse(load(VOTE_MENU_FILE), logger, VOTE_MENU_FILE),
                MenuSettings.parse(load(settings.resourcePack() ? SOUL_MENU_RP_FILE : SOUL_MENU_FILE), logger,
                        settings.resourcePack() ? SOUL_MENU_RP_FILE : SOUL_MENU_FILE));
    }

    private EventExtras extras(EventType type, YamlConfiguration config) {
        return switch (type) {
            case DEATH_CHEST -> DeathChestSettings.parse(config, logger);
            case METEOR -> MeteorSettings.parse(config, logger);
            case BEACON -> BeaconSettings.parse(config, logger);
            case VOLCANO -> VolcanoSettings.parse(config, logger);
            case GEYSER -> GeyserSettings.parse(config, logger);
            case MASSACRE -> MassacreSettings.parse(config, logger);
            case GRAVEYARD -> GraveyardSettings.parse(config, logger);
            case AIRDROP -> AirdropSettings.parse(config, logger);
            case ALTAR -> AltarSettings.parse(config, logger);
            case MONEY_BEACON -> MoneyBeaconSettings.parse(config, logger);
            case MYSTIC_CHEST -> MysticChestSettings.parse(config, logger);
            case END_REWARDS -> EndRewardsSettings.parse(config, logger);
        };
    }
}

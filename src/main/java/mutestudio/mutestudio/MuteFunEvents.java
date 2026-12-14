package mutestudio.mutestudio;

import mutestudio.mutestudio.command.EventCommand;
import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.hook.EventsExpansion;
import mutestudio.mutestudio.hook.PlaceholderHook;
import mutestudio.mutestudio.hook.VaultHook;
import mutestudio.mutestudio.hook.WorldEditHook;
import mutestudio.mutestudio.hook.WorldGuardHook;
import mutestudio.mutestudio.listener.ChestListener;
import mutestudio.mutestudio.listener.DragonListener;
import mutestudio.mutestudio.listener.EventItemListener;
import mutestudio.mutestudio.listener.MassacreListener;
import mutestudio.mutestudio.listener.MenuListener;
import mutestudio.mutestudio.listener.MobListener;
import mutestudio.mutestudio.listener.PlayerListener;
import mutestudio.mutestudio.listener.ProtectionListener;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.VoteManager;
import mutestudio.mutestudio.manager.event.EventContext;
import mutestudio.mutestudio.manager.event.EventFactory;
import mutestudio.mutestudio.service.BlockRecoveryService;
import mutestudio.mutestudio.service.ChestService;
import mutestudio.mutestudio.service.EntityTracker;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.LocationService;
import mutestudio.mutestudio.service.LootService;
import mutestudio.mutestudio.service.PointService;
import mutestudio.mutestudio.service.ScheduleService;
import mutestudio.mutestudio.service.SpotStorage;
import mutestudio.mutestudio.service.TeleportService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.task.EventTickTask;
import mutestudio.mutestudio.task.LocationPoolTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.logging.Level;

public final class MuteFunEvents extends JavaPlugin {

    private static final TextColor BRAND_COLOR = TextColor.color(0xFF3B3B);
    private static final String COMMAND_NAME = "event";
    private static final List<String> BANNER = List.of(
            " __  __      _       ___          ___             _      ",
            "|  \\/  |_  _| |_ ___| __|  _ _ _ | __|_ _____ _ _| |_ ___",
            "| |\\/| | || |  _/ -_) _| || | ' \\| _|\\ V / -_) ' \\  _(_-<",
            "|_|  |_|\\_,_|\\__\\___|_| \\_,_|_||_|___|\\_/\\___|_||_\\__/__/");

    private ConfigManager configs;
    private SpotStorage spots;
    private LootService loot;
    private ChestService chests;
    private EventManager events;
    private VoteManager votes;
    private WorldEditHook schematics;
    private BlockRecoveryService blocks;
    private EventsExpansion expansion;

    @Override
    public void onEnable() {
        printBanner();
        configs = new ConfigManager(this);
        try {
            configs.loadInitial();
        } catch (InvalidConfigurationException exception) {
            getLogger().log(Level.SEVERE, "Конфиги не загружены, плагин выключен", exception);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        PlaceholderHook placeholders = new PlaceholderHook();
        VaultHook economy = new VaultHook();
        WorldGuardHook regions = new WorldGuardHook(getLogger());
        schematics = new WorldEditHook(this, new File(getDataFolder(), ConfigManager.SCHEMATICS_FOLDER));
        TextService text = new TextService(configs, placeholders);
        ItemService items = new ItemService(this, text);
        loot = new LootService(this, configs);
        try {
            loot.reload();
        } catch (InvalidConfigurationException exception) {
            getLogger().log(Level.SEVERE, "Не удалось загрузить таблицы лута", exception);
        }
        chests = new ChestService(this, configs, text, items, loot);
        blocks = new BlockRecoveryService(this);
        spots = new SpotStorage(new File(getDataFolder(), ConfigManager.DATA_FOLDER + "/spots.yml"), getLogger());
        LocationService locations = new LocationService(this, configs, spots);
        EntityTracker entities = new EntityTracker(items);

        schematics.restoreLeftovers();
        blocks.restoreLeftovers();
        regions.removeLeftovers();
        entities.removeLeftovers();
        locations.load();

        EventContext context = new EventContext(this, configs, text, items, loot, chests, schematics, regions, economy,
                blocks, locations, entities);
        events = new EventManager(configs, loot, new EventFactory(context));
        votes = new VoteManager(this, configs, text, items, events);
        ScheduleService schedule = new ScheduleService(configs, events, votes, getLogger());
        TeleportService teleport = new TeleportService(configs, text, events);
        PointService points = new PointService(this, configs, this::reloadAll);

        registerCommand(new EventCommand(this, configs, text, items, loot, events, votes, schedule, teleport, points, this::reloadAll));
        PluginManager plugins = getServer().getPluginManager();
        plugins.registerEvents(new MenuListener(), this);
        plugins.registerEvents(new ChestListener(chests, events), this);
        plugins.registerEvents(new EventItemListener(configs, items, events, text), this);
        plugins.registerEvents(new ProtectionListener(configs, events, chests, entities), this);
        plugins.registerEvents(new MassacreListener(configs, events, text), this);
        plugins.registerEvents(new MobListener(entities), this);
        plugins.registerEvents(new DragonListener(configs, events), this);
        plugins.registerEvents(new PlayerListener(chests, events, votes, teleport), this);

        new EventTickTask(events, votes, schedule, getLogger()).runTaskTimer(this, EventTickTask.PERIOD_TICKS, EventTickTask.PERIOD_TICKS);
        long poolPeriod = configs.get().settings().spawnSearch().poolPeriodTicks();
        new LocationPoolTask(locations, teleport).runTaskTimer(this, poolPeriod, poolPeriod);

        if (placeholders.available()) {
            expansion = new EventsExpansion(this, events, schedule, votes, text);
            expansion.register();
        }
        logHooks(economy, regions, placeholders);
    }

    @Override
    public void onDisable() {
        if (expansion != null) {
            expansion.unregister();
        }
        if (votes != null) {
            votes.cancel();
        }
        if (events != null) {
            events.stopAll();
        }
        if (chests != null) {
            chests.clear();
        }
        if (schematics != null) {
            schematics.restoreAll();
        }
        if (blocks != null) {
            blocks.restoreAll();
            blocks.close();
        }
        if (spots != null) {
            spots.close();
        }
        if (loot != null) {
            loot.close();
        }
    }

    private boolean reloadAll() {
        boolean success = configs.reload();
        try {
            loot.reload();
        } catch (InvalidConfigurationException exception) {
            getLogger().log(Level.SEVERE, "Не удалось перезагрузить таблицы лута", exception);
            success = false;
        }
        return success;
    }

    private void registerCommand(EventCommand executor) {
        PluginCommand command = getCommand(COMMAND_NAME);
        if (command == null) {
            getLogger().severe("Команда /" + COMMAND_NAME + " не найдена в plugin.yml");
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void logHooks(VaultHook economy, WorldGuardHook regions, PlaceholderHook placeholders) {
        getLogger().info("WorldEdit: " + (schematics.available() ? "да" : "нет")
                + " | WorldGuard: " + (regions.available() ? "да" : "нет")
                + " | Vault: " + (economy.available() ? "да" : "нет")
                + " | PlaceholderAPI: " + (placeholders.available() ? "да" : "нет"));
    }

    private void printBanner() {
        var console = getServer().getConsoleSender();
        console.sendMessage(Component.empty());
        for (String line : BANNER) {
            console.sendMessage(Component.text(line, BRAND_COLOR));
        }
        console.sendMessage(Component.empty());
        Component separator = Component.text(" | ", NamedTextColor.GRAY);
        console.sendMessage(Component.text("Версия: ", NamedTextColor.WHITE)
                .append(Component.text(getPluginMeta().getVersion(), BRAND_COLOR))
                .append(separator)
                .append(Component.text("Автор: ", NamedTextColor.WHITE))
                .append(Component.text("klavshan", BRAND_COLOR)));
        console.sendMessage(Component.text("Сделано: ", NamedTextColor.WHITE).append(Component.text("MuteStudio", BRAND_COLOR)));
        console.sendMessage(Component.text("Канал: ", NamedTextColor.WHITE).append(Component.text("https://t.me/mutestudio", BRAND_COLOR)));
        console.sendMessage(Component.empty());
    }
}

package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.model.LootEntry;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LootService {

    public static final String SOUL_PREFIX = "soul:";

    private static final String CHEST_ROOT = "chests";
    private static final String SOUL_ROOT = "souls";
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 5;
    private static final double DEFAULT_CHANCE = 100;

    private final Plugin plugin;
    private final ConfigManager configs;
    private final Logger logger;
    private final AtomicReference<Map<String, List<LootEntry>>> lootTables = new AtomicReference<>(Map.of());
    private final ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "MuteFunEvents-Loot");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicReference<Map<String, List<LootEntry>>> soulTables = new AtomicReference<>(Map.of());

    public LootService(Plugin plugin, ConfigManager configs) {
        this.plugin = plugin;
        this.configs = configs;
        this.logger = plugin.getLogger();
    }

    public void reload() throws InvalidConfigurationException {
        YamlConfiguration config = configs.load(ConfigManager.LOOT_FILE);
        Map<String, List<LootEntry>> loot = readTables(config, CHEST_ROOT);
        Map<String, List<LootEntry>> souls = readTables(config, SOUL_ROOT);
        lootTables.set(loot);
        soulTables.set(souls);
    }

    public Rarity rollRarity() {
        PluginSettings settings = configs.get().settings();
        Collection<Rarity> rarities = settings.rarities().values();
        int total = rarities.stream().mapToInt(Rarity::weight).sum();
        if (total <= 0) {
            return settings.rarity(PluginSettings.DEFAULT_RARITY);
        }
        double roll = Randoms.nextDouble() * total;
        for (Rarity rarity : rarities) {
            if (rarity.weight() <= 0) {
                continue;
            }
            roll -= rarity.weight();
            if (roll < 0) {
                return rarity;
            }
        }
        return settings.rarity(PluginSettings.DEFAULT_RARITY);
    }

    public List<ItemStack> generate(String rarityId, int amount) {
        List<LootEntry> table = table(rarityId);
        List<ItemStack> result = new ArrayList<>(amount);
        if (table.isEmpty()) {
            return result;
        }
        double total = table.stream().mapToDouble(LootEntry::chance).sum();
        for (int index = 0; index < amount; index++) {
            result.add(pick(table, total).createItem());
        }
        return result;
    }

    public Optional<ItemStack> single(String rarityId) {
        List<ItemStack> items = generate(rarityId, 1);
        return items.isEmpty() ? Optional.empty() : Optional.of(items.get(0));
    }

    public Optional<ItemStack> soulReward(String tableId) {
        List<LootEntry> table = soulTables.get().getOrDefault(tableId.toLowerCase(Locale.ROOT), List.of());
        if (table.isEmpty()) {
            return Optional.empty();
        }
        double total = table.stream().mapToDouble(LootEntry::chance).sum();
        return Optional.of(pick(table, total).createItem());
    }

    public List<String> editableTables() {
        List<String> result = new ArrayList<>(configs.get().settings().rarities().keySet());
        lootTables.get().keySet().stream().filter(key -> !result.contains(key)).forEach(result::add);
        soulTables.get().keySet().forEach(key -> result.add(SOUL_PREFIX + key));
        return result;
    }

    public List<ItemStack> tableItems(String tableId) {
        return tableEntries(tableId).stream().map(LootEntry::createItem).toList();
    }

    public void saveTable(String tableId, List<ItemStack> items) {
        boolean soul = tableId.startsWith(SOUL_PREFIX);
        String key = soul ? tableId.substring(SOUL_PREFIX.length()) : tableId;
        List<LootEntry> previous = tableEntries(tableId);
        List<LootEntry> updated = new ArrayList<>(items.size());
        for (ItemStack item : items) {
            double chance = previous.stream().filter(entry -> entry.item().isSimilar(item)).mapToDouble(LootEntry::chance).findFirst().orElse(DEFAULT_CHANCE);
            updated.add(new LootEntry(chance, item.clone()));
        }
        AtomicReference<Map<String, List<LootEntry>>> target = soul ? soulTables : lootTables;
        Map<String, List<LootEntry>> copy = new LinkedHashMap<>(target.get());
        copy.put(key, List.copyOf(updated));
        target.set(Map.copyOf(copy));
        YamlConfiguration config = new YamlConfiguration();
        serialize(config, CHEST_ROOT, lootTables.get());
        serialize(config, SOUL_ROOT, soulTables.get());
        String content = config.saveToString();
        Path path = configs.file(ConfigManager.LOOT_FILE).toPath();
        writer.execute(() -> write(path, content));
    }

    private List<LootEntry> tableEntries(String tableId) {
        if (tableId.startsWith(SOUL_PREFIX)) {
            return soulTables.get().getOrDefault(tableId.substring(SOUL_PREFIX.length()), List.of());
        }
        return lootTables.get().getOrDefault(tableId, List.of());
    }

    private List<LootEntry> table(String rarityId) {
        Map<String, List<LootEntry>> tables = lootTables.get();
        List<LootEntry> table = tables.get(rarityId);
        if (table == null || table.isEmpty()) {
            table = tables.getOrDefault(PluginSettings.DEFAULT_RARITY, List.of());
        }
        return table;
    }

    private static LootEntry pick(List<LootEntry> table, double total) {
        if (total <= 0) {
            return Randoms.pick(table);
        }
        double roll = Randoms.nextDouble() * total;
        for (LootEntry entry : table) {
            roll -= entry.chance();
            if (roll < 0) {
                return entry;
            }
        }
        return table.get(table.size() - 1);
    }

    private Map<String, List<LootEntry>> readTables(YamlConfiguration config, String root) {
        Map<String, List<LootEntry>> result = new LinkedHashMap<>();
        var section = config.getConfigurationSection(root);
        if (section == null) {
            return Map.of();
        }
        for (String key : section.getKeys(false)) {
            List<LootEntry> entries = new ArrayList<>();
            for (Object raw : section.getList(key, List.of())) {
                if (!(raw instanceof Map<?, ?> map)) {
                    continue;
                }
                Object item = map.get("item");
                Object chance = map.get("chance");
                if (item instanceof ItemStack stack && !stack.getType().isAir()) {
                    entries.add(new LootEntry(chance instanceof Number number ? number.doubleValue() : DEFAULT_CHANCE, stack));
                } else {
                    logger.warning("Пропущен неверный предмет в таблице " + root + "." + key);
                }
            }
            result.put(key.toLowerCase(Locale.ROOT), List.copyOf(entries));
        }
        return Map.copyOf(result);
    }

    private static void serialize(YamlConfiguration config, String root, Map<String, List<LootEntry>> tables) {
        for (Map.Entry<String, List<LootEntry>> table : tables.entrySet()) {
            List<Map<String, Object>> entries = new ArrayList<>();
            for (LootEntry entry : table.getValue()) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("chance", entry.chance());
                map.put("item", entry.item());
                entries.add(map);
            }
            config.set(root + "." + table.getKey(), entries);
        }
    }

    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                writer.shutdownNow();
            }
        } catch (InterruptedException exception) {
            writer.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void write(Path path, String content) {
        try {
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            logger.log(Level.SEVERE, "Не удалось сохранить " + path.getFileName(), exception);
        }
    }
}

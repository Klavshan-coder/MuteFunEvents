package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.manager.event.EventChest;
import mutestudio.mutestudio.menu.ChestMenu;
import mutestudio.mutestudio.model.BlockPos;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class ChestService {

    private final Plugin plugin;
    private final ConfigManager configs;
    private final TextService text;
    private final ItemService items;
    private final LootService loot;
    private final Map<BlockPos, EventChest> chests = new HashMap<>();
    private final Map<BlockPos, ChestMenu> menus = new HashMap<>();
    private final Map<BlockPos, ItemStack> coolingItems = new HashMap<>();

    public ChestService(Plugin plugin, ConfigManager configs, TextService text, ItemService items, LootService loot) {
        this.plugin = plugin;
        this.configs = configs;
        this.text = text;
        this.items = items;
        this.loot = loot;
    }

    public void register(EventChest chest) {
        chests.put(chest.pos(), chest);
    }

    public void registerCooling(EventChest chest, ItemStack coolingItem) {
        chests.put(chest.pos(), chest);
        coolingItems.put(chest.pos(), items.markPlaceholder(coolingItem.clone()));
    }

    public void unregister(EventChest chest) {
        chests.remove(chest.pos());
        coolingItems.remove(chest.pos());
        ChestMenu menu = menus.remove(chest.pos());
        if (menu != null) {
            menu.dispose();
        }
    }

    public void closeViewers(EventChest chest) {
        ChestMenu menu = menus.get(chest.pos());
        if (menu != null) {
            new ArrayList<>(menu.getInventory().getViewers()).forEach(viewer -> viewer.closeInventory());
        }
    }

    public void reveal(EventChest chest) {
        ChestMenu menu = menus.get(chest.pos());
        if (menu != null) {
            menu.reveal();
        }
        coolingItems.remove(chest.pos());
    }

    public Optional<EventChest> at(Block block) {
        return Optional.ofNullable(chests.get(BlockPos.of(block)));
    }

    public boolean isChest(Block block) {
        return chests.containsKey(BlockPos.of(block));
    }

    public void open(Player player, EventChest chest) {
        PluginSettings.ChestSettings settings = configs.get().settings().chest();
        if (chest.locked()) {
            if (settings.lockedSound() != null) {
                settings.lockedSound().play(player, chest.location());
            }
            text.send(player, MessageKey.CHEST_LOCKED);
            return;
        }
        menus.computeIfAbsent(chest.pos(), pos -> createMenu(chest, settings.withRealItems(chest.realItems(settings.realItems())))).open(player);
    }

    public void forget(UUID player) {
        menus.values().forEach(menu -> menu.forget(player));
    }

    public void clear() {
        menus.values().forEach(ChestMenu::dispose);
        menus.clear();
        chests.clear();
        coolingItems.clear();
    }

    private ChestMenu createMenu(EventChest chest, PluginSettings.ChestSettings settings) {
        PluginSettings pluginSettings = configs.get().settings();
        List<Integer> freeSlots = new ArrayList<>();
        for (int slot = 0; slot < settings.size(); slot++) {
            freeSlots.add(slot);
        }
        Collections.shuffle(freeSlots);
        Map<Integer, ItemStack> plan = new HashMap<>();
        int amount = Randoms.between(settings.minItems(), settings.maxItems());
        for (ItemStack item : loot.generate(chest.rarity().id(), amount)) {
            if (freeSlots.isEmpty()) {
                break;
            }
            plan.put(freeSlots.remove(freeSlots.size() - 1), item);
        }
        PluginSettings.Decoys decoys = pluginSettings.decoys();
        if (decoys.enabled() && !decoys.types().isEmpty() && !decoys.names().isEmpty()) {
            int decoyAmount = Randoms.between(0, decoys.maxPerChest());
            for (int index = 0; index < decoyAmount && !freeSlots.isEmpty(); index++) {
                ItemStack decoyItem = items.build(Randoms.pick(decoys.types()), 1, Randoms.pick(decoys.names()), List.of(), false, Map.of());
                plan.put(freeSlots.remove(freeSlots.size() - 1), items.markDecoy(decoyItem));
            }
        }
        Map<String, String> placeholders = Placeholders.of("rarity", chest.rarity().name(), "stars", chest.rarity().stars());
        return new ChestMenu(plugin, chest, items, settings, text.component(chest.title(), placeholders), plan,
                coolingItems.get(chest.pos()));
    }
}

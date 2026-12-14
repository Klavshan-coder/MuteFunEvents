package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.config.MenuSettings;
import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.TextService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public abstract class ConfigMenu extends Menu {

    private static final String PLAYER_ACTION = "command";
    private static final String CONSOLE_ACTION = "console";
    private static final String CLOSE_ACTION = "close";
    private static final String PLAYER_PLACEHOLDER = "{player}";

    protected final Player player;
    protected final MenuSettings settings;
    protected final TextService text;
    protected final ItemService items;
    private final Plugin plugin;
    private final Map<Integer, String> slotItems = new HashMap<>();
    private BukkitTask animation;

    protected ConfigMenu(Plugin plugin, Player player, MenuSettings settings, TextService text, ItemService items, String title) {
        this.plugin = plugin;
        this.player = player;
        this.settings = settings;
        this.text = text;
        this.items = items;
        this.inventory = Bukkit.createInventory(this, settings.size(), text.component(player, title, Map.of()));
    }

    public void open() {
        for (MenuSettings.MenuItem item : settings.items().values()) {
            for (int slot : item.slots()) {
                place(item.id(), slot);
            }
        }
        player.openInventory(inventory);
        if (settings.openSound() != null) {
            settings.openSound().play(player);
        }
        startAnimation();
    }

    public void close() {
        if (player.getOpenInventory().getTopInventory().getHolder() == this) {
            player.closeInventory();
        }
    }

    protected void refresh() {
        for (Map.Entry<Integer, String> entry : Map.copyOf(slotItems).entrySet()) {
            place(entry.getValue(), entry.getKey());
        }
    }

    protected abstract Map<String, String> placeholders(MenuSettings.MenuItem item);

    protected abstract void handleAction(String action, String argument, MenuSettings.MenuItem item);

    protected boolean glow(MenuSettings.MenuItem item) {
        return false;
    }

    private void place(String itemId, int slot) {
        MenuSettings.MenuItem item = settings.items().get(itemId);
        if (item == null || slot < 0 || slot >= inventory.getSize()) {
            return;
        }
        Material material = text.material(player, item.material(), Material.STONE);
        ItemStack stack = items.build(player, material, item.amount(), item.name(), item.lore(), glow(item), placeholders(item));
        MenuSettings.ModelData modelData = item.modelData();
        if (!modelData.empty()) {
            stack.editMeta(meta -> {
                CustomModelDataComponent component = meta.getCustomModelDataComponent();
                component.setFloats(modelData.floats());
                component.setFlags(modelData.flags());
                component.setStrings(modelData.strings());
                component.setColors(modelData.colors().stream().map(Parsers::color).flatMap(Optional::stream).toList());
                meta.setCustomModelDataComponent(component);
            });
        }
        inventory.setItem(slot, stack);
        slotItems.put(slot, itemId);
    }

    private void startAnimation() {
        List<MenuSettings.Frame> frames = settings.animation();
        if (frames.isEmpty()) {
            return;
        }
        int lastTick = frames.get(frames.size() - 1).tick();
        int[] tick = {0};
        animation = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (MenuSettings.Frame frame : frames) {
                if (frame.tick() == tick[0]) {
                    frame.operations().forEach(this::apply);
                }
            }
            if (tick[0]++ >= lastTick) {
                stopAnimation();
            }
        }, 0L, 1L);
    }

    private void apply(MenuSettings.Operation operation) {
        switch (operation) {
            case MenuSettings.SetOperation set -> set.slots().forEach(slot -> place(set.item(), slot));
            case MenuSettings.RemoveOperation remove -> remove.slots().forEach(slot -> {
                inventory.setItem(slot, null);
                slotItems.remove(slot);
            });
            case MenuSettings.SoundOperation sound -> sound.sound().play(player);
        }
    }

    private void stopAnimation() {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        if (!isTop(event)) {
            return;
        }
        String itemId = slotItems.get(event.getSlot());
        MenuSettings.MenuItem item = itemId == null ? null : settings.items().get(itemId);
        if (item == null) {
            return;
        }
        for (String action : item.actions()) {
            execute(action.trim(), item);
        }
    }

    private void execute(String raw, MenuSettings.MenuItem item) {
        String[] parts = raw.split("\\s+", 2);
        String action = parts[0].toLowerCase(Locale.ROOT);
        String argument = parts.length > 1 ? parts[1].trim().replace(PLAYER_PLACEHOLDER, player.getName()) : "";
        switch (action) {
            case PLAYER_ACTION -> player.performCommand(argument);
            case CONSOLE_ACTION -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), argument);
            case CLOSE_ACTION -> player.closeInventory();
            default -> handleAction(action, argument, item);
        }
    }

    @Override
    public void onClose(InventoryCloseEvent event) {
        stopAnimation();
        closed();
    }

    protected void closed() {
    }
}

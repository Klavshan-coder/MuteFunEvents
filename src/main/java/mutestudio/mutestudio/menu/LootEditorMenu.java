package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.service.LootService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.Placeholders;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class LootEditorMenu extends Menu {

    private static final int SIZE = 54;

    private final String table;
    private final LootService loot;
    private final TextService text;

    public LootEditorMenu(String table, LootService loot, TextService text, String title) {
        this.table = table;
        this.loot = loot;
        this.text = text;
        this.inventory = Bukkit.createInventory(this, SIZE, text.component(title, Placeholders.of("table", table)));
        List<ItemStack> items = loot.tableItems(table);
        for (int slot = 0; slot < Math.min(SIZE, items.size()); slot++) {
            inventory.setItem(slot, items.get(slot));
        }
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
    }

    @Override
    public void onDrag(InventoryDragEvent event) {
    }

    @Override
    public void onClose(InventoryCloseEvent event) {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : inventory.getContents()) {
            if (item != null && !item.getType().isAir()) {
                items.add(item.clone());
            }
        }
        loot.saveTable(table, items);
        text.send(event.getPlayer(), MessageKey.LOOT_SAVED, Placeholders.of("table", table, "count", items.size()));
    }
}

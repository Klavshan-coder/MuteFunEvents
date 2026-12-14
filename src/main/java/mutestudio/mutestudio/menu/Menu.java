package mutestudio.mutestudio.menu;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public abstract class Menu implements InventoryHolder {

    protected Inventory inventory;

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public abstract void onClick(InventoryClickEvent event);

    public void onDrag(InventoryDragEvent event) {
        event.setCancelled(true);
    }

    public void onClose(InventoryCloseEvent event) {
    }

    protected boolean isTop(InventoryClickEvent event) {
        return event.getClickedInventory() != null && event.getClickedInventory().equals(inventory);
    }
}

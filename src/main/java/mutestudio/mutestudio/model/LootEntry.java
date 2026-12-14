package mutestudio.mutestudio.model;

import org.bukkit.inventory.ItemStack;

public record LootEntry(double chance, ItemStack item) {

    public ItemStack createItem() {
        return item.clone();
    }
}

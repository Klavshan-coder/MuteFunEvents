package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.event.Specs;
import mutestudio.mutestudio.model.EventType;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ItemService {

    private final TextService text;
    private final NamespacedKey miniEventKey;
    private final NamespacedKey rarityKey;
    private final NamespacedKey soulKey;
    private final NamespacedKey decoyKey;
    private final NamespacedKey placeholderKey;
    private final NamespacedKey entityKey;

    public ItemService(Plugin plugin, TextService text) {
        this.text = text;
        this.miniEventKey = new NamespacedKey(plugin, "mini_event");
        this.rarityKey = new NamespacedKey(plugin, "rarity");
        this.soulKey = new NamespacedKey(plugin, "soul");
        this.decoyKey = new NamespacedKey(plugin, "decoy");
        this.placeholderKey = new NamespacedKey(plugin, "placeholder");
        this.entityKey = new NamespacedKey(plugin, "event_entity");
    }

    public ItemStack build(Specs.ItemSpec spec, int amount, Map<String, String> placeholders) {
        return build(spec.material(), amount, spec.name(), spec.lore(), spec.glow(), placeholders);
    }

    public ItemStack build(Material material, int amount, String name, List<String> lore, boolean glow, Map<String, String> placeholders) {
        return build(null, material, amount, name, lore, glow, placeholders);
    }

    public ItemStack build(Player viewer, Material material, int amount, String name, List<String> lore,
                           boolean glow, Map<String, String> placeholders) {
        ItemStack item = new ItemStack(material.isItem() ? material : Material.STONE, Math.max(1, amount));
        item.editMeta(meta -> {
            if (!name.isEmpty()) {
                meta.displayName(text.item(viewer, name, placeholders));
            }
            if (!lore.isEmpty()) {
                meta.lore(text.itemLines(viewer, lore, placeholders));
            }
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
        });
        return item;
    }

    public ItemStack miniEventItem(EventType type, Specs.ItemSpec spec, Material material, String rarity, int amount,
                                   Map<String, String> placeholders) {
        ItemStack item = build(material, amount, spec.name(), spec.lore(), spec.glow(), placeholders);
        item.editMeta(meta -> {
            PersistentDataContainer container = meta.getPersistentDataContainer();
            container.set(miniEventKey, PersistentDataType.STRING, type.key());
            if (rarity != null) {
                container.set(rarityKey, PersistentDataType.STRING, rarity);
            }
        });
        return item;
    }

    public Optional<EventType> miniEventType(ItemStack item) {
        String key = read(item, miniEventKey);
        return key == null ? Optional.empty() : EventType.byKey(key);
    }

    public Optional<String> rarity(ItemStack item) {
        return Optional.ofNullable(read(item, rarityKey));
    }

    public ItemStack soulItem(Specs.ItemSpec spec, int amount) {
        ItemStack item = build(spec, amount, Map.of());
        item.editMeta(meta -> meta.getPersistentDataContainer().set(soulKey, PersistentDataType.BYTE, (byte) 1));
        return item;
    }

    public boolean isSoul(ItemStack item) {
        return has(item, soulKey);
    }

    public ItemStack markDecoy(ItemStack item) {
        item.editMeta(meta -> meta.getPersistentDataContainer().set(decoyKey, PersistentDataType.BYTE, (byte) 1));
        return item;
    }

    public boolean isDecoy(ItemStack item) {
        return has(item, decoyKey);
    }

    public ItemStack markPlaceholder(ItemStack item) {
        item.editMeta(meta -> meta.getPersistentDataContainer().set(placeholderKey, PersistentDataType.BYTE, (byte) 1));
        return item;
    }

    public boolean isPlaceholder(ItemStack item) {
        return has(item, placeholderKey);
    }

    public void markEntity(Entity entity) {
        entity.getPersistentDataContainer().set(entityKey, PersistentDataType.BYTE, (byte) 1);
    }

    public boolean isEventEntity(Entity entity) {
        return entity.getPersistentDataContainer().has(entityKey, PersistentDataType.BYTE);
    }

    private boolean has(ItemStack item, NamespacedKey key) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private String read(ItemStack item, NamespacedKey key) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }
}

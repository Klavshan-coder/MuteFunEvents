package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.config.MenuSettings;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.LootService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.Placeholders;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Optional;

public final class SoulMenu extends ConfigMenu {

    private static final String EXCHANGE_ACTION = "exchange";
    private static final float SOUND_VOLUME = 1f;
    private static final float FAIL_PITCH = 1f;
    private static final float SUCCESS_PITCH = 1.4f;

    private final LootService loot;

    public SoulMenu(Plugin plugin, Player player, MenuSettings settings, TextService text, ItemService items, LootService loot) {
        super(plugin, player, settings, text, items, settings.title());
        this.loot = loot;
    }

    @Override
    protected Map<String, String> placeholders(MenuSettings.MenuItem item) {
        return Placeholders.of("cost", cost(item));
    }

    @Override
    protected void handleAction(String action, String argument, MenuSettings.MenuItem item) {
        if (EXCHANGE_ACTION.equals(action) && !argument.isEmpty()) {
            exchange(argument.split(" ")[0], cost(item));
        }
    }

    private static int cost(MenuSettings.MenuItem item) {
        for (String action : item.actions()) {
            String[] parts = action.trim().split("\\s+");
            if (parts.length >= 3 && EXCHANGE_ACTION.equalsIgnoreCase(parts[0])) {
                try {
                    return Math.max(1, Integer.parseInt(parts[2]));
                } catch (NumberFormatException exception) {
                    return item.amount();
                }
            }
        }
        return item.amount();
    }

    private void exchange(String table, int cost) {
        Map<String, String> values = Placeholders.of("cost", cost);
        PlayerInventory inventory = player.getInventory();
        int owned = 0;
        for (ItemStack stack : inventory.getStorageContents()) {
            if (items.isSoul(stack)) {
                owned += stack.getAmount();
            }
        }
        if (owned < cost) {
            text.send(player, MessageKey.SOULS_NOT_ENOUGH, Placeholders.merge(values, Placeholders.of("owned", owned)));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, SOUND_VOLUME, FAIL_PITCH);
            return;
        }
        Optional<ItemStack> reward = loot.soulReward(table);
        if (reward.isEmpty()) {
            text.send(player, MessageKey.SOULS_EMPTY);
            return;
        }
        int left = cost;
        ItemStack[] contents = inventory.getStorageContents();
        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack stack = contents[slot];
            if (!items.isSoul(stack)) {
                continue;
            }
            int take = Math.min(left, stack.getAmount());
            stack.setAmount(stack.getAmount() - take);
            left -= take;
            contents[slot] = stack.getAmount() <= 0 ? null : stack;
        }
        inventory.setStorageContents(contents);
        inventory.addItem(reward.get()).values().forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        text.send(player, MessageKey.SOULS_EXCHANGED, values);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SOUND_VOLUME, SUCCESS_PITCH);
    }
}

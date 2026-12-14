package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.EventDefinition;
import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.Placeholders;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.Optional;

public final class EventItemListener implements Listener {

    private final ConfigManager configs;
    private final ItemService items;
    private final EventManager events;
    private final TextService text;

    public EventItemListener(ConfigManager configs, ItemService items, EventManager events, TextService text) {
        this.configs = configs;
        this.items = items;
        this.events = events;
        this.text = text;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        ItemStack hand = event.getItemInHand();
        Optional<EventType> type = items.miniEventType(hand);
        if (type.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        EventManager.PlaceResult result = events.place(type.get(), event.getBlockPlaced().getLocation(), player,
                items.rarity(hand).orElse(null));
        if (result == EventManager.PlaceResult.STARTED) {
            if (player.getGameMode() != GameMode.CREATIVE) {
                ItemStack held = player.getInventory().getItem(event.getHand());
                held.setAmount(held.getAmount() - 1);
                player.getInventory().setItem(event.getHand(), held.getAmount() <= 0 ? null : held);
            }
            return;
        }
        Optional<EventSettings> settings = configs.get().event(type.get()).map(EventDefinition::settings);
        Map<String, String> values = Placeholders.of(
                "min_y", settings.map(value -> value.placement().minY()).orElse(0),
                "max_y", settings.map(value -> value.placement().maxY()).orElse(0),
                "event", settings.map(EventSettings::name).orElse(type.get().key()));
        String override = switch (result) {
            case WRONG_WORLD -> "wrong-world";
            case TOO_LOW -> "too-low";
            case TOO_HIGH -> "too-high";
            case TOO_CLOSE -> "occupied";
            case LIMIT -> "limit";
            default -> "";
        };
        String custom = settings.map(value -> value.placementMessages().get(override)).orElse(null);
        if (custom != null && !custom.isEmpty()) {
            text.send(player, custom, values);
            return;
        }
        MessageKey key = switch (result) {
            case WRONG_WORLD -> MessageKey.WRONG_WORLD;
            case TOO_LOW -> MessageKey.TOO_LOW;
            case TOO_HIGH -> MessageKey.TOO_HIGH;
            case TOO_CLOSE -> MessageKey.OCCUPIED;
            case LIMIT -> MessageKey.LIMIT_REACHED;
            case DISABLED -> MessageKey.EVENT_DISABLED;
            case FAILED, STARTED -> MessageKey.EVENT_START_FAILED;
        };
        text.send(player, key, values);
    }
}

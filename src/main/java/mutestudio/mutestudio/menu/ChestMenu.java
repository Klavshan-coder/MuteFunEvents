package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.manager.event.EventChest;
import mutestudio.mutestudio.service.ItemService;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ChestMenu extends Menu {

    private static final long MILLIS_PER_TICK = 50L;
    private static final Set<InventoryAction> TAKE_ACTIONS = Set.of(
            InventoryAction.PICKUP_ALL, InventoryAction.PICKUP_HALF, InventoryAction.PICKUP_ONE,
            InventoryAction.PICKUP_SOME, InventoryAction.MOVE_TO_OTHER_INVENTORY);

    private final EventChest chest;
    private final ItemService items;
    private final PluginSettings.ChestSettings settings;
    private final Map<Integer, ItemStack> plan;
    private final ItemStack coolingItem;
    private final Deque<Integer> pendingSlots;
    private final Map<UUID, Long> lastTake = new HashMap<>();
    private BukkitTask fillTask;
    private boolean revealed;

    public ChestMenu(Plugin plugin, EventChest chest, ItemService items, PluginSettings.ChestSettings settings,
                     Component title, Map<Integer, ItemStack> plan, ItemStack coolingItem) {
        this.chest = chest;
        this.items = items;
        this.settings = settings;
        this.plan = new HashMap<>(plan);
        this.coolingItem = coolingItem;
        this.revealed = coolingItem == null;
        this.inventory = Bukkit.createInventory(this, settings.size(), title);
        List<Integer> slots = new ArrayList<>(plan.keySet());
        Collections.shuffle(slots);
        this.pendingSlots = new ArrayDeque<>(slots);
        this.fillTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::fillStep, 1L, settings.fillPeriodTicks());
    }

    public EventChest chest() {
        return chest;
    }

    public void open(Player player) {
        player.openInventory(inventory);
        if (settings.openSound() != null) {
            settings.openSound().play(player, chest.location());
        }
    }

    public void reveal() {
        if (revealed) {
            return;
        }
        revealed = true;
        for (Map.Entry<Integer, ItemStack> entry : plan.entrySet()) {
            ItemStack current = inventory.getItem(entry.getKey());
            if (current != null && items.isPlaceholder(current)) {
                inventory.setItem(entry.getKey(), entry.getValue());
            }
        }
    }

    public void forget(UUID player) {
        lastTake.remove(player);
    }

    public void dispose() {
        if (fillTask != null) {
            fillTask.cancel();
            fillTask = null;
        }
        for (HumanEntity viewer : new ArrayList<>(inventory.getViewers())) {
            viewer.closeInventory();
        }
        lastTake.clear();
        plan.clear();
    }

    private void fillStep() {
        for (int step = 0; step < settings.fillPerStep() && !pendingSlots.isEmpty(); step++) {
            int slot = pendingSlots.poll();
            ItemStack planned = plan.get(slot);
            inventory.setItem(slot, revealed || items.isDecoy(planned) ? planned : coolingItem.clone());
        }
        if (pendingSlots.isEmpty() && fillTask != null) {
            fillTask.cancel();
            fillTask = null;
        }
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        if (!isTop(event)) {
            if (event.isShiftClick() || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
            }
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) {
            event.setCancelled(true);
            return;
        }
        if (items.isPlaceholder(clicked)) {
            event.setCancelled(true);
            playLocked(player);
            return;
        }
        if (items.isDecoy(clicked)) {
            event.setCancelled(true);
            inventory.setItem(event.getSlot(), null);
            plan.remove(event.getSlot());
            playLocked(player);
            return;
        }
        if (settings.realItems()) {
            if (!TAKE_ACTIONS.contains(event.getAction())) {
                event.setCancelled(true);
                return;
            }
            plan.remove(event.getSlot());
            playTake(player);
            return;
        }
        event.setCancelled(true);
        long now = System.currentTimeMillis();
        Long previous = lastTake.get(player.getUniqueId());
        if (previous != null && now - previous < settings.takeDelayTicks() * MILLIS_PER_TICK) {
            return;
        }
        lastTake.put(player.getUniqueId(), now);
        inventory.setItem(event.getSlot(), null);
        plan.remove(event.getSlot());
        player.getInventory().addItem(clicked).values()
                .forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        playTake(player);
    }

    private void playLocked(Player player) {
        if (settings.lockedSound() != null) {
            settings.lockedSound().play(player);
        }
    }

    private void playTake(Player player) {
        if (settings.takeSound() != null) {
            settings.takeSound().play(player);
        }
    }
}

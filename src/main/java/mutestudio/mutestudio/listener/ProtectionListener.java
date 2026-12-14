package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.service.ChestService;
import mutestudio.mutestudio.service.EntityTracker;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.EntitiesLoadEvent;

import java.util.List;

public final class ProtectionListener implements Listener {

    private final ConfigManager configs;
    private final EventManager events;
    private final ChestService chests;
    private final EntityTracker entities;

    public ProtectionListener(ConfigManager configs, EventManager events, ChestService chests, EntityTracker entities) {
        this.configs = configs;
        this.events = events;
        this.chests = chests;
        this.entities = entities;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (blocked(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEventBreak(BlockBreakEvent event) {
        if (!chests.isChest(event.getBlock()) && events.handleBreak(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (blocked(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        filter(event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        filter(event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFireworkDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (entities.isLeftover(damager) || entities.owner(damager).isPresent() && damager instanceof Firework) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (entities.owner(event.getEntity()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entities.isLeftover(entity)) {
                entity.remove();
            }
        }
    }

    private boolean blocked(Player player, Block block) {
        if (chests.isChest(block)) {
            return true;
        }
        return events.isProtected(block.getLocation()) && !player.hasPermission(configs.get().settings().permissions().admin());
    }

    private void filter(List<Block> blocks) {
        blocks.removeIf(block -> chests.isChest(block) || events.isProtected(block.getLocation()));
    }
}

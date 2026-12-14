package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.service.ChestService;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class ChestListener implements Listener {

    private final ChestService chests;
    private final EventManager events;

    public ChestListener(ChestService chests, EventManager events) {
        this.chests = chests;
        this.events = events;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null) {
            return;
        }
        var chest = chests.at(block);
        if (chest.isPresent()) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) {
                chests.open(event.getPlayer(), chest.get());
            }
            return;
        }
        if (events.isProtected(block.getLocation()) && isInteractive(block)) {
            event.setCancelled(true);
        }
    }

    private static boolean isInteractive(Block block) {
        return block.getType() == Material.RESPAWN_ANCHOR || block.getState(false) instanceof TileState;
    }
}

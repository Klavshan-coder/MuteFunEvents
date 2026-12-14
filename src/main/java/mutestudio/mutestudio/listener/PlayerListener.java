package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.VoteManager;
import mutestudio.mutestudio.service.ChestService;
import mutestudio.mutestudio.service.TeleportService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public final class PlayerListener implements Listener {

    private final ChestService chests;
    private final EventManager events;
    private final VoteManager votes;
    private final TeleportService teleport;

    public PlayerListener(ChestService chests, EventManager events, VoteManager votes, TeleportService teleport) {
        this.chests = chests;
        this.events = events;
        this.votes = votes;
        this.teleport = teleport;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID player = event.getPlayer().getUniqueId();
        chests.forget(player);
        events.forget(player);
        votes.forget(player);
        teleport.forget(player);
    }
}

package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.EventDefinition;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.config.event.MassacreSettings;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.event.MassacreEvent;
import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class MassacreListener implements Listener {

    private final EventManager events;
    private final TextService text;
    private final ConfigManager configs;

    public MassacreListener(ConfigManager configs, EventManager events, TextService text) {
        this.configs = configs;
        this.events = events;
        this.text = text;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.NETHER_PORTAL) {
            return;
        }
        MassacreSettings current = configs.get().event(EventType.MASSACRE)
                .map(EventDefinition::extras)
                .filter(MassacreSettings.class::isInstance)
                .map(MassacreSettings.class::cast)
                .orElse(null);
        if (current == null || !event.getFrom().getWorld().getName().equals(current.exitWorld())) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        Optional<MassacreEvent> massacre = events.massacre();
        if (massacre.isEmpty()) {
            text.send(player, current.portalInactive(), Map.of());
            return;
        }
        if (!massacre.get().portalOpen() || massacre.get().arena().isEmpty()) {
            text.send(player, current.portalClosed(), massacre.get().placeholders());
            return;
        }
        player.teleportAsync(massacre.get().arena().get());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        Optional<MassacreEvent> massacre = events.massacre();
        if (massacre.isEmpty() || player.hasPermission(configs.get().settings().permissions().admin())) {
            return;
        }
        MassacreSettings current = massacre.get().extra();
        if (!player.getWorld().getName().equals(current.arenaWorld())) {
            return;
        }
        String root = event.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
        if (current.blockedCommands().contains(root)) {
            event.setCancelled(true);
            text.send(player, MessageKey.MASSACRE_COMMAND_BLOCKED, Placeholders.of("command", root));
        }
    }
}

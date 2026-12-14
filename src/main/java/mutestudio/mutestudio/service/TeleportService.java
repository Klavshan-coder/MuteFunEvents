package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.event.ActiveEvent;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.Randoms;
import mutestudio.mutestudio.util.TimeFormat;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class TeleportService {

    private static final long MILLIS_PER_SECOND = 1000L;
    private static final int ATTEMPTS = 12;
    private static final double FULL_CIRCLE = Math.PI * 2;
    private static final int CHUNK_SHIFT = 4;

    private final ConfigManager configs;
    private final TextService text;
    private final EventManager events;
    private final Map<UUID, Long> cooldowns = new HashMap<>();

    public TeleportService(ConfigManager configs, TextService text, EventManager events) {
        this.configs = configs;
        this.text = text;
        this.events = events;
    }

    public void teleport(Player player) {
        PluginSettings.TeleportSettings settings = configs.get().settings().teleport();
        List<ActiveEvent> targets = events.activeMain().stream()
                .filter(event -> event.settings().teleport() && event.spawned()).toList();
        if (!settings.enabled() || targets.isEmpty()) {
            text.send(player, MessageKey.TELEPORT_NO_EVENTS);
            return;
        }
        long now = System.currentTimeMillis();
        Long until = cooldowns.get(player.getUniqueId());
        if (until != null && until > now) {
            text.send(player, MessageKey.TELEPORT_COOLDOWN, Placeholders.of("time", TimeFormat.pretty((until - now) / MILLIS_PER_SECOND)));
            return;
        }
        ActiveEvent event = Randoms.pick(targets);
        Location center = event.center().orElseThrow();
        cooldowns.put(player.getUniqueId(), now + settings.cooldownSeconds() * MILLIS_PER_SECOND);
        findSpot(center, settings, ATTEMPTS).thenAccept(destination -> {
            if (destination == null) {
                cooldowns.remove(player.getUniqueId());
                text.send(player, MessageKey.TELEPORT_FAILED);
                return;
            }
            player.teleportAsync(destination).thenAccept(success -> {
                if (success) {
                    text.send(player, MessageKey.TELEPORT_SUCCESS, event.placeholders());
                }
            });
        });
    }

    public void forget(UUID player) {
        Long until = cooldowns.get(player);
        if (until != null && until <= System.currentTimeMillis()) {
            cooldowns.remove(player);
        }
    }

    public void purge() {
        long now = System.currentTimeMillis();
        cooldowns.values().removeIf(until -> until <= now);
    }

    private static CompletableFuture<Location> findSpot(Location center, PluginSettings.TeleportSettings settings, int attemptsLeft) {
        World world = center.getWorld();
        if (world == null || attemptsLeft <= 0) {
            return CompletableFuture.completedFuture(null);
        }
        double angle = Randoms.between(0, FULL_CIRCLE);
        double distance = Randoms.between(settings.minDistance(), Math.max(settings.minDistance() + 1, settings.maxDistance()));
        int x = (int) Math.floor(center.getX() + Math.cos(angle) * distance);
        int z = (int) Math.floor(center.getZ() + Math.sin(angle) * distance);
        return world.getChunkAtAsync(x >> CHUNK_SHIFT, z >> CHUNK_SHIFT, true).thenCompose(chunk -> {
            Block ground = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (ground.isLiquid() || !ground.getType().isSolid()) {
                return findSpot(center, settings, attemptsLeft - 1);
            }
            return CompletableFuture.completedFuture(ground.getLocation().add(0.5, 1, 0.5));
        });
    }
}

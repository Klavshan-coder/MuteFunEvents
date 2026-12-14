package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.EventDefinition;
import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.model.BlockPos;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LocationService {

    private static final int GENERATE_NOW_ATTEMPTS = 6;

    private final Plugin plugin;
    private final ConfigManager configs;
    private final SpotStorage storage;
    private final Logger logger;
    private final Map<String, Deque<BlockPos>> pools = new HashMap<>();
    private final Deque<BlockPos> recent = new ArrayDeque<>();
    private final Set<String> generating = new HashSet<>();

    public LocationService(Plugin plugin, ConfigManager configs, SpotStorage storage) {
        this.plugin = plugin;
        this.configs = configs;
        this.storage = storage;
        this.logger = plugin.getLogger();
    }

    public void load() {
        SpotStorage.Snapshot snapshot = storage.load();
        int limit = configs.get().settings().spawnSearch().recentLimit();
        recent.clear();
        snapshot.history().stream().limit(limit).forEach(recent::addLast);
        pools.clear();
        snapshot.pools().forEach((key, list) -> pools.put(key, new ArrayDeque<>(list)));
    }

    public void save() {
        storage.save(pools, recent);
    }

    public void refill() {
        PluginSettings.SpawnSearch spawnSearch = configs.get().settings().spawnSearch();
        for (EventDefinition definition : configs.get().events().values()) {
            EventSettings settings = definition.settings();
            EventSettings.Placement placement = settings.placement();
            if (!settings.enabled() || !settings.type().scheduled() || !placement.random() || placement.schematic().isBlank()) {
                continue;
            }
            String key = placement.poolKey();
            Deque<BlockPos> pool = pools.computeIfAbsent(key, ignored -> new ArrayDeque<>());
            if (pool.size() >= spawnSearch.poolSize() || !generating.add(key)) {
                continue;
            }
            search(placement, spawnSearch.attemptsPerRun()).whenComplete((found, error) -> {
                generating.remove(key);
                if (error != null) {
                    logger.log(Level.WARNING, "Ошибка генерации локации", error);
                    return;
                }
                found.ifPresent(location -> {
                    BlockPos pos = BlockPos.of(location);
                    pool.add(pos);
                    save();
                });
            });
        }
    }

    public CompletableFuture<Optional<Location>> take(EventSettings.Placement placement) {
        if (!placement.random()) {
            World world = Bukkit.getWorld(placement.fixedWorld());
            return CompletableFuture.completedFuture(world == null ? Optional.empty()
                    : Optional.of(new Location(world, placement.fixedX(), placement.fixedY(), placement.fixedZ())));
        }
        Deque<BlockPos> pool = pools.get(placement.poolKey());
        while (pool != null && !pool.isEmpty()) {
            BlockPos pos = pool.poll();
            save();
            Optional<Location> location = pos.toLocation();
            if (location.isPresent() && farFromRecent(location.get())) {
                return CompletableFuture.completedFuture(location);
            }
        }
        return search(placement, GENERATE_NOW_ATTEMPTS);
    }

    public void markUsed(Location location) {
        BlockPos pos = BlockPos.of(location);
        recent.addFirst(pos);
        int limit = configs.get().settings().spawnSearch().recentLimit();
        while (recent.size() > limit) {
            recent.removeLast();
        }
        save();
    }

    private CompletableFuture<Optional<Location>> search(EventSettings.Placement placement, int attempts) {
        World world = Bukkit.getWorld(placement.world());
        if (world == null) {
            logger.warning("Мир '" + placement.world() + "' для генерации не найден");
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return new SpotSearch(world, placement, configs.get().settings().spawnSearch(), this::farFromRecent).run(attempts);
    }

    private boolean farFromRecent(Location location) {
        int minDistance = configs.get().settings().spawnSearch().recentMinDistance();
        long squared = (long) minDistance * minDistance;
        List<BlockPos> snapshot = new ArrayList<>(recent);
        for (BlockPos pos : snapshot) {
            if (!pos.world().equals(location.getWorld().getName())) {
                continue;
            }
            long dx = pos.x() - location.getBlockX();
            long dz = pos.z() - location.getBlockZ();
            if (dx * dx + dz * dz < squared) {
                return false;
            }
        }
        return true;
    }
}

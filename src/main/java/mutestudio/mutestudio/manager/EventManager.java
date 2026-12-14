package mutestudio.mutestudio.manager;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.EventDefinition;
import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.config.event.MoneyBeaconSettings;
import mutestudio.mutestudio.manager.event.ActiveEvent;
import mutestudio.mutestudio.manager.event.EventFactory;
import mutestudio.mutestudio.manager.event.MassacreEvent;
import mutestudio.mutestudio.manager.event.MoneyBeaconEvent;
import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.service.LootService;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class EventManager {

    public enum StartResult {
        STARTED,
        DISABLED,
        ALREADY_ACTIVE,
        FAILED
    }

    public enum PlaceResult {
        STARTED,
        DISABLED,
        WRONG_WORLD,
        TOO_LOW,
        TOO_HIGH,
        TOO_CLOSE,
        LIMIT,
        FAILED
    }

    private final ConfigManager configs;
    private final LootService loot;
    private final EventFactory factory;
    private final List<ActiveEvent> active = new ArrayList<>();

    public EventManager(ConfigManager configs, LootService loot, EventFactory factory) {
        this.configs = configs;
        this.loot = loot;
        this.factory = factory;
    }

    public CompletableFuture<StartResult> start(EventType type) {
        Optional<EventDefinition> definition = configs.get().event(type);
        if (definition.isEmpty() || !definition.get().settings().enabled() || type.placed()) {
            return CompletableFuture.completedFuture(StartResult.DISABLED);
        }
        if (isActive(type)) {
            return CompletableFuture.completedFuture(StartResult.ALREADY_ACTIVE);
        }
        ActiveEvent event = factory.createMain(definition.get(), loot.rollRarity());
        active.add(event);
        return event.begin().thenApply(success -> {
            if (!success) {
                active.remove(event);
                return StartResult.FAILED;
            }
            return StartResult.STARTED;
        });
    }

    public CompletableFuture<StartResult> startRandom() {
        List<EventType> candidates = new ArrayList<>(enabledMainTypes().stream().filter(type -> !isActive(type)).toList());
        if (candidates.isEmpty()) {
            return CompletableFuture.completedFuture(StartResult.DISABLED);
        }
        Collections.shuffle(candidates);
        return startFirst(candidates, 0);
    }

    private CompletableFuture<StartResult> startFirst(List<EventType> candidates, int index) {
        return start(candidates.get(index)).thenCompose(result -> {
            if (result == StartResult.FAILED && index + 1 < candidates.size()) {
                return startFirst(candidates, index + 1);
            }
            return CompletableFuture.completedFuture(result);
        });
    }

    public PlaceResult place(EventType type, Location location, Player player, String rarityId) {
        Optional<EventDefinition> definition = configs.get().event(type);
        if (definition.isEmpty() || !definition.get().settings().enabled() || !type.placed()) {
            return PlaceResult.DISABLED;
        }
        EventSettings settings = definition.get().settings();
        EventSettings.Placement placement = settings.placement();
        if (!placement.world().isBlank() && !"*".equals(placement.world()) && !placement.world().equals(location.getWorld().getName())) {
            return PlaceResult.WRONG_WORLD;
        }
        if (location.getBlockY() < placement.minY()) {
            return PlaceResult.TOO_LOW;
        }
        if (location.getBlockY() > placement.maxY()) {
            return PlaceResult.TOO_HIGH;
        }
        if (definition.get().extras() instanceof MoneyBeaconSettings beacon
                && active.stream().filter(event -> event.type() == type && !event.finished()).count() >= beacon.limit()) {
            return PlaceResult.LIMIT;
        }
        for (ActiveEvent event : active) {
            Optional<Location> center = event.center();
            if (center.isEmpty() || event.finished() || !center.get().getWorld().equals(location.getWorld())) {
                continue;
            }
            double minDistance = placement.radius() + (event.type().scheduled() ? event.settings().radius() : event.settings().placement().radius());
            if (center.get().distanceSquared(location) < minDistance * minDistance) {
                return PlaceResult.TOO_CLOSE;
            }
        }
        PluginSettings pluginSettings = configs.get().settings();
        Rarity rarity = rarityId == null || PluginSettings.RANDOM_RARITY.equals(rarityId) ? loot.rollRarity() : pluginSettings.rarity(rarityId);
        ActiveEvent event = factory.createMini(definition.get(), rarity, location, player.getUniqueId());
        active.add(event);
        if (!event.begin().getNow(false)) {
            active.remove(event);
            return PlaceResult.FAILED;
        }
        return PlaceResult.STARTED;
    }

    public void tick() {
        for (ActiveEvent event : List.copyOf(active)) {
            event.tick();
        }
        active.removeIf(ActiveEvent::finished);
    }

    public boolean stop(EventType type) {
        boolean stopped = false;
        for (ActiveEvent event : List.copyOf(active)) {
            if (event.type() == type) {
                event.stop();
                stopped = true;
            }
        }
        active.removeIf(ActiveEvent::finished);
        return stopped;
    }

    public boolean stopAll() {
        boolean any = !active.isEmpty();
        for (ActiveEvent event : List.copyOf(active)) {
            event.stop();
        }
        active.clear();
        return any;
    }

    public boolean isActive(EventType type) {
        return active.stream().anyMatch(event -> event.type() == type && !event.finished());
    }

    public List<ActiveEvent> active() {
        return List.copyOf(active);
    }

    public List<ActiveEvent> activeMain() {
        return active.stream().filter(event -> event.type().scheduled() && !event.finished()).toList();
    }

    public List<EventType> enabledMainTypes() {
        return configs.get().events().values().stream()
                .map(EventDefinition::settings)
                .filter(settings -> settings.enabled() && settings.type().scheduled())
                .map(EventSettings::type)
                .sorted()
                .toList();
    }

    public Optional<MassacreEvent> massacre() {
        return active.stream().filter(MassacreEvent.class::isInstance).map(MassacreEvent.class::cast)
                .filter(event -> !event.finished()).findFirst();
    }

    public boolean handleBreak(Player player, Block block) {
        for (ActiveEvent event : active) {
            if (!event.finished() && event.protects(block.getLocation()) && event.onProtectedBreak(player, block)) {
                return true;
            }
        }
        return false;
    }

    public boolean isProtected(Location location) {
        for (ActiveEvent event : active) {
            if (event.protects(location)) {
                return true;
            }
        }
        return false;
    }

    public void forget(UUID player) {
        for (ActiveEvent event : active) {
            event.forgetPlayer(player);
            if (event instanceof MoneyBeaconEvent beacon) {
                beacon.forgetWarnings(player);
            }
        }
    }
}

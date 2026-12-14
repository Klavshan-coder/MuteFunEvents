package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.Rarity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public abstract class PlacedEvent extends ActiveEvent {

    private final Location placed;
    private final UUID placer;

    protected PlacedEvent(EventContext ctx, EventSettings settings, Rarity rarity, Location placed, UUID placer) {
        super(ctx, settings, rarity);
        this.placed = placed.getBlock().getLocation();
        this.placer = placer;
    }

    protected final Location placed() {
        return placed.clone();
    }

    protected final UUID placer() {
        return placer;
    }

    @Override
    protected final CompletableFuture<Optional<Location>> resolveLocation() {
        return CompletableFuture.completedFuture(Optional.of(placed.clone()));
    }

    @Override
    protected final boolean spawn(Location target) {
        setCenter(target);
        Cuboid zone = Cuboid.around(target, settings.placement().radius());
        Cuboid area = Cuboid.around(target, 1);
        setProtectedArea(area);
        createRegion(area);
        createRegion(zone, settings.placement().zoneFlags(), ZONE_REGION_PRIORITY, "_zone");
        return spawnMini(target);
    }

    @Override
    public Map<String, String> placeholders() {
        Map<String, String> values = new LinkedHashMap<>(super.placeholders());
        OfflinePlayer player = Bukkit.getOfflinePlayer(placer);
        values.put("player", player.getName() == null ? "?" : player.getName());
        return values;
    }

    protected abstract boolean spawnMini(Location target);
}

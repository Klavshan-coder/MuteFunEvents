package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.model.BlockPos;
import mutestudio.mutestudio.model.Rarity;
import org.bukkit.Location;

import java.util.UUID;

public final class EventChest {

    private final UUID owner;
    private final BlockPos pos;
    private final Location location;
    private final String title;
    private final Rarity rarity;
    private final boolean cooling;
    private final Boolean realItems;
    private boolean locked = true;

    public EventChest(UUID owner, Location location, String title, Rarity rarity, boolean cooling, Boolean realItems) {
        this.owner = owner;
        this.location = location.getBlock().getLocation();
        this.pos = BlockPos.of(this.location);
        this.title = title;
        this.rarity = rarity;
        this.cooling = cooling;
        this.realItems = realItems;
    }

    public boolean unlocked() {
        return !locked;
    }

    public boolean realItems(boolean fallback) {
        return realItems == null ? fallback : realItems;
    }

    public UUID owner() {
        return owner;
    }

    public BlockPos pos() {
        return pos;
    }

    public Location location() {
        return location.clone();
    }

    public String title() {
        return title;
    }

    public Rarity rarity() {
        return rarity;
    }

    public boolean cooling() {
        return cooling;
    }

    public boolean locked() {
        return locked;
    }

    public void unlock() {
        locked = false;
    }

    public void lock() {
        locked = true;
    }
}

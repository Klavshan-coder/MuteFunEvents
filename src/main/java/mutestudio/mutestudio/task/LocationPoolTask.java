package mutestudio.mutestudio.task;

import mutestudio.mutestudio.service.LocationService;
import mutestudio.mutestudio.service.TeleportService;
import org.bukkit.scheduler.BukkitRunnable;

public final class LocationPoolTask extends BukkitRunnable {

    private final LocationService locations;
    private final TeleportService teleport;

    public LocationPoolTask(LocationService locations, TeleportService teleport) {
        this.locations = locations;
        this.teleport = teleport;
    }

    @Override
    public void run() {
        locations.refill();
        teleport.purge();
    }
}

package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.EndRewardsSettings;
import mutestudio.mutestudio.model.BlockPos;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.Rarity;
import org.bukkit.Location;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class EndRewardsEvent extends ActiveEvent {

    private final EndRewardsSettings extra;

    public EndRewardsEvent(EventContext ctx, EventSettings settings, EndRewardsSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    @Override
    protected boolean requiresTarget() {
        return false;
    }

    @Override
    protected boolean spawn(Location target) {
        List<Location> points = new ArrayList<>();
        for (BlockPos pos : extra.points()) {
            pos.toLocation().ifPresent(points::add);
        }
        if (points.isEmpty()) {
            ctx.plugin().getLogger().warning("Нет точек для наград Энда (end.points)");
            return false;
        }
        Collections.shuffle(points);
        List<Location> chosen = points.subList(0, Math.min(extra.chests(), points.size()));
        Cuboid area = null;
        for (Location location : chosen) {
            Block block = location.getBlock();
            placeBlock(block, extra.chestBlock().createBlockData());
            addChest(block.getLocation(), false);
            Location middle = block.getLocation().add(0.5, 0.5, 0.5);
            Effects.spawn(extra.appearParticle(), middle);
            Effects.play(extra.appearSound(), middle);
            Cuboid single = Cuboid.around(block.getLocation(), 1);
            area = area == null ? single : area.union(single);
        }
        setCenter(average(chosen));
        setProtectedArea(area);
        return true;
    }

    private static Location average(List<Location> locations) {
        double x = 0;
        double y = 0;
        double z = 0;
        for (Location location : locations) {
            x += location.getX();
            y += location.getY();
            z += location.getZ();
        }
        int count = locations.size();
        return new Location(locations.get(0).getWorld(), x / count, y / count, z / count);
    }
}

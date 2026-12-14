package mutestudio.mutestudio.hook;

import mutestudio.mutestudio.model.Cuboid;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.InvalidFlagFormat;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public final class WorldGuardHook {

    public static final String REGION_PREFIX = "mutefunevents_";

    private static final String PLUGIN_NAME = "WorldGuard";

    private final boolean available;
    private final Logger logger;

    public WorldGuardHook(Logger logger) {
        this.logger = logger;
        this.available = Bukkit.getPluginManager().isPluginEnabled(PLUGIN_NAME);
    }

    public boolean available() {
        return available;
    }

    public String create(String suffix, Cuboid cuboid, Map<String, String> flags, int priority) {
        if (!available) {
            return null;
        }
        World world = Bukkit.getWorld(cuboid.world());
        RegionManager manager = world == null ? null : manager(world);
        if (manager == null) {
            return null;
        }
        String id = (REGION_PREFIX + suffix).toLowerCase(Locale.ROOT);
        ProtectedCuboidRegion region = new ProtectedCuboidRegion(id,
                BlockVector3.at(cuboid.minX(), cuboid.minY(), cuboid.minZ()),
                BlockVector3.at(cuboid.maxX(), cuboid.maxY(), cuboid.maxZ()));
        region.setPriority(priority);
        FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
        for (Map.Entry<String, String> entry : flags.entrySet()) {
            Flag<?> flag = Flags.fuzzyMatchFlag(registry, entry.getKey());
            if (flag == null) {
                logger.warning("Флаг WorldGuard '" + entry.getKey() + "' не найден, пропущен");
                continue;
            }
            try {
                applyFlag(region, flag, entry.getValue());
            } catch (InvalidFlagFormat exception) {
                logger.warning("Неверное значение флага " + entry.getKey() + ": " + exception.getMessage());
            }
        }
        manager.addRegion(region);
        return id;
    }

    public void remove(String world, String id) {
        if (!available || id == null) {
            return;
        }
        World bukkitWorld = Bukkit.getWorld(world);
        RegionManager manager = bukkitWorld == null ? null : manager(bukkitWorld);
        if (manager != null) {
            manager.removeRegion(id);
        }
    }

    public void removeLeftovers() {
        if (!available) {
            return;
        }
        for (World world : Bukkit.getWorlds()) {
            RegionManager manager = manager(world);
            if (manager == null) {
                continue;
            }
            for (String id : new ArrayList<>(manager.getRegions().keySet())) {
                if (id.startsWith(REGION_PREFIX)) {
                    manager.removeRegion(id);
                }
            }
        }
    }

    private RegionManager manager(World world) {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
    }

    private static <V> void applyFlag(ProtectedRegion region, Flag<V> flag, String input) throws InvalidFlagFormat {
        FlagContext context = FlagContext.create().setInput(input).setObject("region", region).build();
        region.setFlag(flag, flag.parseInput(context));
    }
}

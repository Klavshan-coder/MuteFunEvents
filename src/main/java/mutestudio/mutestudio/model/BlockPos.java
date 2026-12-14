package mutestudio.mutestudio.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.Optional;

public record BlockPos(String world, int x, int y, int z) {

    private static final String SEPARATOR = ";";

    public static BlockPos of(Block block) {
        return new BlockPos(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    public static BlockPos of(Location location) {
        return new BlockPos(location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public static Optional<BlockPos> parse(String raw) {
        String[] parts = raw.trim().split(SEPARATOR);
        if (parts.length < 4) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BlockPos(parts[0],
                    (int) Math.floor(Double.parseDouble(parts[1])),
                    (int) Math.floor(Double.parseDouble(parts[2])),
                    (int) Math.floor(Double.parseDouble(parts[3]))));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    public Optional<Location> toLocation() {
        World bukkitWorld = Bukkit.getWorld(world);
        return bukkitWorld == null ? Optional.empty() : Optional.of(new Location(bukkitWorld, x, y, z));
    }

    public Location center(World bukkitWorld) {
        return new Location(bukkitWorld, x + 0.5, y + 0.5, z + 0.5);
    }

    public String serialize() {
        return world + SEPARATOR + x + SEPARATOR + y + SEPARATOR + z;
    }
}

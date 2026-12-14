package mutestudio.mutestudio.model;

import org.bukkit.Location;

public record Cuboid(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public boolean contains(Location location) {
        if (location.getWorld() == null || !location.getWorld().getName().equals(world)) {
            return false;
        }
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public Cuboid expand(int horizontal, int vertical) {
        return new Cuboid(world, minX - horizontal, minY - vertical, minZ - horizontal,
                maxX + horizontal, maxY + vertical, maxZ + horizontal);
    }

    public Cuboid union(Cuboid other) {
        return new Cuboid(world, Math.min(minX, other.minX), Math.min(minY, other.minY), Math.min(minZ, other.minZ),
                Math.max(maxX, other.maxX), Math.max(maxY, other.maxY), Math.max(maxZ, other.maxZ));
    }

    public static Cuboid around(Location center, int radius) {
        return new Cuboid(center.getWorld().getName(),
                center.getBlockX() - radius, center.getBlockY() - radius, center.getBlockZ() - radius,
                center.getBlockX() + radius, center.getBlockY() + radius, center.getBlockZ() + radius);
    }
}

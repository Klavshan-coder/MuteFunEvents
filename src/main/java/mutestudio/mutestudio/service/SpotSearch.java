package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

final class SpotSearch {

    private static final int CHUNK_SHIFT = 4;
    private static final int SPREAD_TRIES_MULTIPLIER = 4;

    private final World world;
    private final EventSettings.Placement placement;
    private final EventSettings.Terrain terrain;
    private final PluginSettings.SpawnSearch config;
    private final Predicate<Location> farFromRecent;
    private final long deadline;
    private final long syncBudget;
    private final List<Candidate> passed = new ArrayList<>();
    private final CompletableFuture<Optional<Location>> result = new CompletableFuture<>();
    private long syncSpent;
    private int clustersLeft;

    private record Candidate(Location location, int roughness) {
    }

    SpotSearch(World world, EventSettings.Placement placement, PluginSettings.SpawnSearch config, Predicate<Location> farFromRecent) {
        this.world = world;
        this.placement = placement;
        this.terrain = placement.terrain();
        this.config = config;
        this.farFromRecent = farFromRecent;
        this.deadline = System.currentTimeMillis() + config.fillMillis();
        this.syncBudget = TimeUnit.MILLISECONDS.toNanos(config.syncMillis());
    }

    CompletableFuture<Optional<Location>> run(int clusters) {
        clustersLeft = clusters;
        nextCluster();
        return result;
    }

    private int reach() {
        return terrain.flatRadius() > 0 ? terrain.flatRadius() : config.defaultReach();
    }

    private boolean expired() {
        return System.currentTimeMillis() > deadline || syncSpent > syncBudget;
    }

    private void nextCluster() {
        if (clustersLeft-- <= 0 || expired()) {
            finish();
            return;
        }
        Location spawn = world.getSpawnLocation();
        int radius = placement.radius();
        int centerX = spawn.getBlockX() + Randoms.between(-radius, radius);
        int centerZ = spawn.getBlockZ() + Randoms.between(-radius, radius);
        checkNext(clusterPoints(centerX, centerZ), 0);
    }

    private List<int[]> clusterPoints(int centerX, int centerZ) {
        int half = config.clusterSize() / 2;
        double minDistance = reach() * config.spreadFactor();
        double minSquared = minDistance * minDistance;
        List<int[]> points = new ArrayList<>();
        int tries = config.clusterPoints() * SPREAD_TRIES_MULTIPLIER;
        for (int attempt = 0; attempt < tries && points.size() < config.clusterPoints(); attempt++) {
            int x = centerX + Randoms.between(-half, half);
            int z = centerZ + Randoms.between(-half, half);
            boolean spaced = points.stream().allMatch(point -> {
                long dx = point[0] - x;
                long dz = point[1] - z;
                return dx * dx + dz * dz >= minSquared;
            });
            if (spaced) {
                points.add(new int[]{x, z});
            }
        }
        return points;
    }

    private void checkNext(List<int[]> points, int index) {
        if (passed.size() >= terrain.candidates() || expired()) {
            finish();
            return;
        }
        if (index >= points.size()) {
            nextCluster();
            return;
        }
        int[] point = points.get(index);
        loadAround(point[0], point[1]).whenComplete((ignored, error) -> {
            if (error == null) {
                long started = System.nanoTime();
                evaluate(point[0], point[1]).ifPresent(passed::add);
                syncSpent += System.nanoTime() - started;
            }
            checkNext(points, index + 1);
        });
    }

    private CompletableFuture<Void> loadAround(int x, int z) {
        int extent = reach() + Math.max(config.ringMargin(), config.waterMargin())
                + Math.max(terrain.floorCheck() ? terrain.floorRadius() : 0, terrain.airCheck() ? terrain.airRadius() : 0);
        List<CompletableFuture<Chunk>> chunks = new ArrayList<>();
        for (int chunkX = (x - extent) >> CHUNK_SHIFT; chunkX <= (x + extent) >> CHUNK_SHIFT; chunkX++) {
            for (int chunkZ = (z - extent) >> CHUNK_SHIFT; chunkZ <= (z + extent) >> CHUNK_SHIFT; chunkZ++) {
                chunks.add(world.getChunkAtAsync(chunkX, chunkZ, true));
            }
        }
        return CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new));
    }

    private Optional<Candidate> evaluate(int x, int z) {
        Block ground = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING);
        int y = ground.getY();
        if (y < placement.minY() || y > placement.maxY()) {
            return Optional.empty();
        }
        if (ground.isLiquid() || placement.blockedSurfaces().contains(ground.getType())) {
            return Optional.empty();
        }
        Biome biome = ground.getBiome();
        if (placement.blockedBiomes().contains(biome)
                || !placement.allowedBiomes().isEmpty() && !placement.allowedBiomes().contains(biome)) {
            return Optional.empty();
        }
        Location location = new Location(world, x, y + 1, z);
        if (!farFromRecent.test(location)) {
            return Optional.empty();
        }
        int reach = reach();
        int allowed = terrain.maxHeightDiff() > 0 ? terrain.maxHeightDiff() : Math.max(1, (int) Math.ceil(reach / config.relaxFactor()));
        int roughness = 0;
        for (int ring : new int[]{reach, reach + config.ringMargin()}) {
            for (int index = 0; index < config.ringPoints(); index++) {
                double angle = Math.PI * 2 * index / config.ringPoints();
                Block block = world.getHighestBlockAt(x + (int) Math.round(Math.cos(angle) * ring),
                        z + (int) Math.round(Math.sin(angle) * ring), HeightMap.MOTION_BLOCKING);
                int difference = Math.abs(block.getY() - y);
                if (block.isLiquid() || difference > allowed) {
                    return Optional.empty();
                }
                roughness += difference;
            }
        }
        if (config.waterMargin() > 0 && liquidNear(x, z, reach + config.waterMargin())) {
            return Optional.empty();
        }
        if (terrain.floorCheck() && !solidFloor(x, y, z)) {
            return Optional.empty();
        }
        if (terrain.airCheck() && !freeAbove(x, y, z)) {
            return Optional.empty();
        }
        return Optional.of(new Candidate(location, roughness));
    }

    private boolean liquidNear(int x, int z, int radius) {
        for (int index = 0; index < config.ringPoints(); index++) {
            double angle = Math.PI * 2 * index / config.ringPoints();
            Block block = world.getHighestBlockAt(x + (int) Math.round(Math.cos(angle) * radius),
                    z + (int) Math.round(Math.sin(angle) * radius), HeightMap.MOTION_BLOCKING);
            if (block.isLiquid()) {
                return true;
            }
        }
        return false;
    }

    private boolean solidFloor(int x, int y, int z) {
        int radius = terrain.floorRadius();
        for (int dx = -radius; dx <= radius; dx += terrain.floorStep()) {
            for (int dz = -radius; dz <= radius; dz += terrain.floorStep()) {
                if (dx * dx + dz * dz <= radius * radius && !world.getBlockAt(x + dx, y, z + dz).getType().isSolid()) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean freeAbove(int x, int y, int z) {
        int radius = terrain.airRadius();
        for (int dx = -radius; dx <= radius; dx += terrain.airStep()) {
            for (int dz = -radius; dz <= radius; dz += terrain.airStep()) {
                if (dx * dx + dz * dz > radius * radius) {
                    continue;
                }
                for (int dy = 1; dy <= terrain.airHeight(); dy++) {
                    if (world.getBlockAt(x + dx, y + dy, z + dz).getType().isSolid()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void finish() {
        if (!result.isDone()) {
            result.complete(passed.stream().min(Comparator.comparingInt(Candidate::roughness)).map(Candidate::location));
        }
    }
}

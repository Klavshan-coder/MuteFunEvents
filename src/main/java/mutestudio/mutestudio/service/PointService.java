package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.event.DeathChestSettings;
import mutestudio.mutestudio.config.event.EndRewardsSettings;
import mutestudio.mutestudio.config.event.MassacreSettings;
import mutestudio.mutestudio.model.EventType;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BooleanSupplier;

public final class PointService {

    private static final double HALF = 0.5;

    private final Plugin plugin;
    private final ConfigManager configs;
    private final BooleanSupplier reloader;

    public PointService(Plugin plugin, ConfigManager configs, BooleanSupplier reloader) {
        this.plugin = plugin;
        this.configs = configs;
        this.reloader = reloader;
    }

    public CompletableFuture<Integer> addMassacrePoint(MassacreSettings.Tier tier, Location location) {
        String value = String.format(Locale.ROOT, "%s;%.1f;%.1f;%.1f", location.getWorld().getName(),
                location.getBlockX() + HALF, (double) location.getBlockY(), location.getBlockZ() + HALF);
        return append(EventType.MASSACRE.file(), MassacreSettings.SPAWN_POINTS_PATH + "." + tier.key(), value);
    }

    public CompletableFuture<String> addDeathChestPoint(Block block) {
        String value = block.getWorld().getName() + ";" + block.getX() + ";" + block.getY() + ";" + block.getZ() + ";"
                + block.getBlockData().getAsString();
        return append(EventType.DEATH_CHEST.file(), DeathChestSettings.POINTS_PATH, value).thenApply(count -> value);
    }

    public CompletableFuture<String> addEndPoint(Block block) {
        Block above = block.getRelative(BlockFace.UP);
        String value = above.getWorld().getName() + ";" + above.getX() + ";" + above.getY() + ";" + above.getZ();
        return append(EventType.END_REWARDS.file(), EndRewardsSettings.POINTS_PATH, value).thenApply(count -> value);
    }

    private CompletableFuture<Integer> append(String file, String path, String value) {
        CompletableFuture<Integer> result = new CompletableFuture<>();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                YamlConfiguration config = configs.load(file);
                List<String> points = new ArrayList<>(config.getStringList(path));
                points.add(value);
                config.set(path, points);
                config.save(configs.file(file));
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    reloader.getAsBoolean();
                    result.complete(points.size());
                });
            } catch (IOException | InvalidConfigurationException exception) {
                result.completeExceptionally(new CompletionException(exception));
            }
        });
        return result;
    }
}

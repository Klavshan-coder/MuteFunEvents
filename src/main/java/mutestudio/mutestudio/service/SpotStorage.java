package mutestudio.mutestudio.service;

import mutestudio.mutestudio.model.BlockPos;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SpotStorage {

    private static final String POOLS = "pools";
    private static final String HISTORY = "history";
    private static final String KEY = "key";
    private static final String SPOTS = "spots";
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 5;

    public record Snapshot(Map<String, List<BlockPos>> pools, List<BlockPos> history) {
    }

    private final File file;
    private final Logger logger;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "MuteFunEvents-Spots");
        thread.setDaemon(true);
        return thread;
    });

    public SpotStorage(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    public Snapshot load() {
        if (!file.isFile()) {
            return new Snapshot(Map.of(), List.of());
        }
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            logger.log(Level.WARNING, "Не удалось прочитать " + file.getName() + ", точки будут найдены заново", exception);
            return new Snapshot(Map.of(), List.of());
        }
        Map<String, List<BlockPos>> pools = new HashMap<>();
        for (Map<?, ?> entry : config.getMapList(POOLS)) {
            Object key = entry.get(KEY);
            Object spots = entry.get(SPOTS);
            if (key != null && spots instanceof List<?> list) {
                pools.put(String.valueOf(key), parse(list.stream().map(String::valueOf).toList()));
            }
        }
        return new Snapshot(pools, parse(config.getStringList(HISTORY)));
    }

    public void save(Map<String, ? extends Collection<BlockPos>> pools, Collection<BlockPos> history) {
        YamlConfiguration config = new YamlConfiguration();
        List<Map<String, Object>> entries = new ArrayList<>();
        pools.forEach((key, list) -> entries.add(Map.of(KEY, key, SPOTS, list.stream().map(BlockPos::serialize).toList())));
        config.set(POOLS, entries);
        config.set(HISTORY, history.stream().map(BlockPos::serialize).toList());
        String content = config.saveToString();
        if (writer.isShutdown()) {
            write(content);
        } else {
            writer.execute(() -> write(content));
        }
    }

    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                writer.shutdownNow();
            }
        } catch (InterruptedException exception) {
            writer.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void write(String content) {
        Path target = file.toPath();
        try {
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Не удалось сохранить " + file.getName(), exception);
        }
    }

    private static List<BlockPos> parse(List<String> raw) {
        List<BlockPos> result = new ArrayList<>();
        for (String line : raw) {
            BlockPos.parse(line).ifPresent(result::add);
        }
        return result;
    }
}

package mutestudio.mutestudio.service;

import mutestudio.mutestudio.model.BlockPos;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class BlockRecoveryService {

    private static final String FILE_NAME = "data/blocks.yml";
    private static final String ROOT = "Blocks";
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 5;

    private record Original(BlockPos pos, String data) {
    }

    private final Logger logger;
    private final File file;
    private final Map<UUID, List<Original>> originals = new HashMap<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "MuteFunEvents-BlockRecovery");
        thread.setDaemon(true);
        return thread;
    });

    public BlockRecoveryService(Plugin plugin) {
        this.logger = plugin.getLogger();
        this.file = new File(plugin.getDataFolder(), FILE_NAME);
    }

    public void place(UUID owner, Block block, BlockData data) {
        BlockPos pos = BlockPos.of(block);
        List<Original> list = originals.computeIfAbsent(owner, key -> new ArrayList<>());
        if (list.stream().noneMatch(original -> original.pos().equals(pos))) {
            list.add(new Original(pos, block.getBlockData().getAsString()));
        }
        block.setBlockData(data, false);
        persist();
    }

    public void restore(UUID owner) {
        List<Original> list = originals.remove(owner);
        if (list == null) {
            return;
        }
        for (int index = list.size() - 1; index >= 0; index--) {
            apply(list.get(index));
        }
        persist();
    }

    public void restoreAll() {
        for (UUID owner : List.copyOf(originals.keySet())) {
            restore(owner);
        }
    }

    public void restoreLeftovers() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            logger.log(Level.WARNING, "Не удалось прочитать " + FILE_NAME, exception);
            return;
        }
        int restored = 0;
        for (Map<?, ?> raw : config.getMapList(ROOT)) {
            BlockPos.parse(String.valueOf(raw.get("Pos"))).ifPresent(pos -> apply(new Original(pos, String.valueOf(raw.get("Data")))));
            restored++;
        }
        if (restored > 0) {
            logger.info("Восстановлено блоков после незавершённых ивентов: " + restored);
        }
        originals.clear();
        persist();
    }

    private void apply(Original original) {
        World world = Bukkit.getWorld(original.pos().world());
        if (world == null) {
            return;
        }
        try {
            world.getBlockAt(original.pos().x(), original.pos().y(), original.pos().z())
                    .setBlockData(Bukkit.createBlockData(original.data()), false);
        } catch (IllegalArgumentException exception) {
            logger.warning("Не удалось восстановить блок " + original.pos().serialize());
        }
    }

    private void persist() {
        List<Map<String, String>> entries = new ArrayList<>();
        for (List<Original> list : originals.values()) {
            for (Original original : list) {
                Map<String, String> entry = new LinkedHashMap<>();
                entry.put("Pos", original.pos().serialize());
                entry.put("Data", original.data());
                entries.add(entry);
            }
        }
        YamlConfiguration config = new YamlConfiguration();
        config.set(ROOT, entries);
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
        try {
            File parent = file.getParentFile();
            if (!parent.exists() && !parent.mkdirs()) {
                logger.warning("Не удалось создать папку " + parent);
                return;
            }
            Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Не удалось сохранить " + FILE_NAME, exception);
        }
    }
}

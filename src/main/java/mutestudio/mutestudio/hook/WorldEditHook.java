package mutestudio.mutestudio.hook;

import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.util.Randoms;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardWriter;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.block.BlockTypes;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class WorldEditHook {

    private static final String PLUGIN_NAME = "WorldEdit";
    private static final String FAWE_NAME = "FastAsyncWorldEdit";
    private static final String RECOVERY_FOLDER = "data/recovery";
    private static final String SCHEMATIC_EXTENSION = ".schem";
    private static final String META_EXTENSION = ".yml";
    private static final String WRITE_FORMAT = "sponge";
    private static final String WRITE_FORMAT_FALLBACK = "schem";
    private static final int UNDO_PICK_ATTEMPTS_MULTIPLIER = 6;

    public record PasteResult(UUID id, Cuboid bounds, Location origin) {
    }

    private record Backup(String world, Clipboard clipboard, BlockVector3 min) {
    }

    private final Plugin plugin;
    private final Logger logger;
    private final File schematicFolder;
    private final File recoveryFolder;
    private final boolean available;
    private final Map<UUID, Backup> backups = new HashMap<>();

    public WorldEditHook(Plugin plugin, File schematicFolder) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.schematicFolder = schematicFolder;
        this.recoveryFolder = new File(plugin.getDataFolder(), RECOVERY_FOLDER);
        this.available = Bukkit.getPluginManager().isPluginEnabled(PLUGIN_NAME) || Bukkit.getPluginManager().isPluginEnabled(FAWE_NAME);
    }

    public boolean available() {
        return available;
    }

    public boolean exists(String schematic) {
        return new File(schematicFolder, schematic).isFile();
    }

    public Optional<PasteResult> paste(String schematic, Location at, Vector offset, boolean ignoreAir, boolean clearAbove,
                                       int clearHeight, boolean clearInterior, int fillBelow) {
        if (!available) {
            logger.warning("WorldEdit/FAWE не найден — схематики недоступны");
            return Optional.empty();
        }
        File file = new File(schematicFolder, schematic);
        ClipboardFormat format = ClipboardFormats.findByFile(file);
        if (!file.isFile() || format == null) {
            logger.warning("Схематика не найдена или не поддерживается: " + file.getName());
            return Optional.empty();
        }
        World world = at.getWorld();
        if (world == null) {
            return Optional.empty();
        }
        try (FileInputStream input = new FileInputStream(file); ClipboardReader reader = format.getReader(input)) {
            Clipboard clipboard = reader.read();
            BlockVector3 target = BlockVector3.at(at.getBlockX() + offset.getBlockX(), at.getBlockY() + offset.getBlockY(), at.getBlockZ() + offset.getBlockZ());
            BlockVector3 shift = target.subtract(clipboard.getOrigin());
            BlockVector3 min = clipboard.getRegion().getMinimumPoint().add(shift);
            BlockVector3 max = clipboard.getRegion().getMaximumPoint().add(shift);
            BlockVector3 backupMax = clearAbove ? max.add(0, clearHeight, 0) : max;
            backupMax = BlockVector3.at(backupMax.getX(), Math.min(backupMax.getY(), world.getMaxHeight() - 1), backupMax.getZ());
            BlockVector3 backupMin = BlockVector3.at(min.getX(), Math.max(world.getMinHeight(), min.getY() - fillBelow), min.getZ());
            com.sk89q.worldedit.world.World weWorld = BukkitAdapter.adapt(world);
            CuboidRegion backupRegion = new CuboidRegion(weWorld, backupMin, backupMax);
            BlockArrayClipboard backup = new BlockArrayClipboard(backupRegion);
            backup.setOrigin(backupMin);
            try (EditSession session = WorldEdit.getInstance().newEditSession(weWorld)) {
                ForwardExtentCopy copy = new ForwardExtentCopy(session, backupRegion, backup, backupMin);
                copy.setCopyingEntities(false);
                Operations.complete(copy);
            }
            UUID id = UUID.randomUUID();
            backups.put(id, new Backup(world.getName(), backup, backupMin));
            persistBackup(id, world.getName(), backup, backupMin);
            try (EditSession session = WorldEdit.getInstance().newEditSession(weWorld)) {
                if (clearAbove && backupMax.getY() > max.getY()) {
                    session.setBlocks(new CuboidRegion(weWorld, BlockVector3.at(min.getX(), max.getY() + 1, min.getZ()), backupMax),
                            BlockTypes.AIR.getDefaultState());
                }
                if (clearInterior) {
                    session.setBlocks(new CuboidRegion(weWorld, min, max), BlockTypes.AIR.getDefaultState());
                }
                Operations.complete(new ClipboardHolder(clipboard).createPaste(session).to(target).ignoreAirBlocks(ignoreAir).build());
            }
            if (fillBelow > 0) {
                fillBelow(world, min, max, fillBelow);
            }
            Cuboid bounds = new Cuboid(world.getName(), min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
            return Optional.of(new PasteResult(id, bounds, new Location(world, target.getX(), target.getY(), target.getZ())));
        } catch (IOException | WorldEditException | RuntimeException exception) {
            logger.log(Level.SEVERE, "Не удалось вставить схематику " + schematic, exception);
            return Optional.empty();
        }
    }

    private void fillBelow(World world, BlockVector3 min, BlockVector3 max, int depth) {
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                Block floor = world.getBlockAt(x, min.getY(), z);
                if (!floor.getType().isOccluding()) {
                    continue;
                }
                for (int y = min.getY() - 1; y >= Math.max(world.getMinHeight(), min.getY() - depth); y--) {
                    Block below = world.getBlockAt(x, y, z);
                    if (below.getType().isSolid()) {
                        break;
                    }
                    below.setBlockData(floor.getBlockData(), false);
                }
            }
        }
    }

    public void restore(UUID id) {
        Backup backup = backups.remove(id);
        if (backup != null) {
            pasteBackup(backup);
            deleteRecovery(id);
        }
    }

    public void restoreGradually(UUID id, Cuboid bounds, PluginSettings.RestoreEffects effects, Runnable done) {
        World world = Bukkit.getWorld(bounds.world());
        if (!backups.containsKey(id) || world == null || effects == null || !effects.enabled() || effects.maxBlocks() <= 0) {
            restore(id);
            done.run();
            return;
        }
        int[] played = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!backups.containsKey(id) || played[0] >= effects.maxBlocks()) {
                task[0].cancel();
                restore(id);
                done.run();
                return;
            }
            playRestoreEffect(world, bounds, effects, played[0]);
            played[0]++;
        }, 1L, 1L);
    }

    public void restoreAll() {
        for (UUID id : Map.copyOf(backups).keySet()) {
            restore(id);
        }
    }

    public void restoreLeftovers() {
        if (!available || !recoveryFolder.isDirectory()) {
            return;
        }
        File[] metas = recoveryFolder.listFiles((dir, name) -> name.endsWith(META_EXTENSION));
        if (metas == null) {
            return;
        }
        for (File meta : metas) {
            String rawId = meta.getName().substring(0, meta.getName().length() - META_EXTENSION.length());
            try {
                UUID id = UUID.fromString(rawId);
                YamlConfiguration config = new YamlConfiguration();
                config.load(meta);
                File schematic = new File(recoveryFolder, rawId + SCHEMATIC_EXTENSION);
                ClipboardFormat format = ClipboardFormats.findByFile(schematic);
                if (format == null) {
                    logger.warning("Файл восстановления повреждён: " + schematic.getName());
                    continue;
                }
                try (FileInputStream input = new FileInputStream(schematic); ClipboardReader reader = format.getReader(input)) {
                    Clipboard clipboard = reader.read();
                    BlockVector3 min = BlockVector3.at(config.getInt("X"), config.getInt("Y"), config.getInt("Z"));
                    if (Bukkit.getWorld(config.getString("World", "")) == null) {
                        logger.warning("Мир для восстановления не найден: " + config.getString("World"));
                        continue;
                    }
                    pasteBackup(new Backup(config.getString("World"), clipboard, min));
                    deleteRecovery(id);
                    logger.info("Восстановлена местность после незавершённого ивента " + id);
                }
            } catch (IOException | InvalidConfigurationException | IllegalArgumentException exception) {
                logger.log(Level.WARNING, "Не удалось восстановить " + meta.getName(), exception);
            }
        }
    }

    private void pasteBackup(Backup backup) {
        World world = Bukkit.getWorld(backup.world());
        if (world == null) {
            return;
        }
        com.sk89q.worldedit.world.World weWorld = BukkitAdapter.adapt(world);
        try (EditSession session = WorldEdit.getInstance().newEditSession(weWorld)) {
            Operations.complete(new ClipboardHolder(backup.clipboard()).createPaste(session)
                    .to(backup.min()).ignoreAirBlocks(false).build());
        } catch (WorldEditException | RuntimeException exception) {
            logger.log(Level.SEVERE, "Не удалось восстановить местность", exception);
        }
    }

    private void playRestoreEffect(World world, Cuboid bounds, PluginSettings.RestoreEffects effects, int index) {
        for (int attempt = 0; attempt < UNDO_PICK_ATTEMPTS_MULTIPLIER; attempt++) {
            Block block = world.getBlockAt(Randoms.between(bounds.minX(), bounds.maxX()),
                    Randoms.between(bounds.minY(), bounds.maxY()), Randoms.between(bounds.minZ(), bounds.maxZ()));
            if (block.getType().isAir()) {
                continue;
            }
            Location center = block.getLocation().add(0.5, 0.5, 0.5);
            world.spawnParticle(Particle.BLOCK, center, effects.particleAmount(), effects.particleSpread(),
                    effects.particleSpread(), effects.particleSpread(), 0, block.getBlockData());
            if (index % effects.soundEvery() == 0) {
                world.playSound(center, block.getBlockData().getSoundGroup().getBreakSound(), effects.volume(), effects.pitch());
            }
            return;
        }
    }

    private void persistBackup(UUID id, String world, Clipboard clipboard, BlockVector3 min) {
        ClipboardFormat format = ClipboardFormats.findByAlias(WRITE_FORMAT);
        if (format == null) {
            format = ClipboardFormats.findByAlias(WRITE_FORMAT_FALLBACK);
        }
        if (format == null) {
            logger.warning("Нет формата для сохранения резервной копии, восстановление после краша недоступно");
            return;
        }
        ClipboardFormat writeFormat = format;
        YamlConfiguration meta = new YamlConfiguration();
        meta.set("World", world);
        meta.set("X", min.getX());
        meta.set("Y", min.getY());
        meta.set("Z", min.getZ());
        String metaContent = meta.saveToString();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            if (!recoveryFolder.exists() && !recoveryFolder.mkdirs()) {
                logger.warning("Не удалось создать папку " + RECOVERY_FOLDER);
                return;
            }
            File schematic = new File(recoveryFolder, id + SCHEMATIC_EXTENSION);
            try (FileOutputStream output = new FileOutputStream(schematic); ClipboardWriter writer = writeFormat.getWriter(output)) {
                writer.write(clipboard);
                java.nio.file.Files.writeString(new File(recoveryFolder, id + META_EXTENSION).toPath(), metaContent);
            } catch (IOException exception) {
                logger.log(Level.WARNING, "Не удалось сохранить резервную копию местности", exception);
            }
        });
    }

    private void deleteRecovery(UUID id) {
        File schematic = new File(recoveryFolder, id + SCHEMATIC_EXTENSION);
        File meta = new File(recoveryFolder, id + META_EXTENSION);
        Runnable delete = () -> {
            if (meta.exists() && !meta.delete()) {
                logger.warning("Не удалось удалить " + meta.getName());
            }
            if (schematic.exists() && !schematic.delete()) {
                logger.warning("Не удалось удалить " + schematic.getName());
            }
        };
        if (plugin.isEnabled()) {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, delete);
        } else {
            delete.run();
        }
    }
}

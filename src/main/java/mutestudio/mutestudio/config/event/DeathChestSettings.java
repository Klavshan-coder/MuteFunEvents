package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.BlockPos;
import mutestudio.mutestudio.model.ParticleSpec;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

public record DeathChestSettings(
        List<ChestPoint> points,
        boolean restoreBlock,
        Arena arena,
        Aura aura,
        Specs.CircleParticles ring,
        int ambientPeriod,
        ParticleSpec ambientSmoke,
        ParticleSpec ambientSouls) implements EventExtras {

    public static final String POINTS_PATH = "death-chest.points";

    private static final int BLOCK_DATA_INDEX = 4;
    private static final int DEFAULT_AURA_RADIUS = 10;
    private static final int DEFAULT_AURA_SECONDS = 10;

    public record ChestPoint(BlockPos pos, BlockData data) {
    }

    public record Arena(boolean enabled, String world, Vector from, Vector to, String region) {
    }

    public record Aura(boolean enabled, int radius, PotionEffectType effect, int amplifier, int seconds) {
    }

    public static DeathChestSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "death-chest");
        List<ChestPoint> points = new ArrayList<>();
        for (String raw : section.getStringList("points")) {
            Optional<BlockPos> pos = BlockPos.parse(raw);
            if (pos.isEmpty()) {
                logger.warning("Неверная точка сундука смерти: " + raw);
                continue;
            }
            points.add(new ChestPoint(pos.get(), blockData(raw, logger)));
        }
        ConfigurationSection arena = Sections.child(section, "arena");
        ConfigurationSection aura = Sections.child(section, "aura");
        ConfigurationSection ambient = Sections.child(section, "ambient");
        return new DeathChestSettings(List.copyOf(points),
                section.getBoolean("restore-block", true),
                new Arena(arena.contains("from") && arena.contains("to"),
                        arena.getString("world", "spawn"),
                        Parsers.triple(arena.getString("from")),
                        Parsers.triple(arena.getString("to")),
                        arena.getString("region", "")),
                new Aura(aura.getBoolean("enabled", true),
                        Math.max(1, aura.getInt("radius", DEFAULT_AURA_RADIUS)),
                        Parsers.effect(aura.getString("effect", "glowing")).orElse(PotionEffectType.GLOWING),
                        Math.max(0, aura.getInt("level", 1) - 1),
                        Math.max(1, aura.getInt("seconds", DEFAULT_AURA_SECONDS))),
                Specs.ring(Sections.child(section, "ring"), logger),
                Math.max(1, ambient.getInt("period", 1)),
                Specs.particle(ambient, "smoke", logger),
                Specs.particle(ambient, "souls", logger));
    }

    private static BlockData blockData(String raw, Logger logger) {
        String[] parts = raw.split(";");
        if (parts.length > BLOCK_DATA_INDEX) {
            try {
                return Bukkit.createBlockData(parts[BLOCK_DATA_INDEX].trim());
            } catch (IllegalArgumentException exception) {
                logger.warning("Неверный блок в точке сундука смерти: " + raw);
            }
        }
        return Material.ENDER_CHEST.createBlockData();
    }
}

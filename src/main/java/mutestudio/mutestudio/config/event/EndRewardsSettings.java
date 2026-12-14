package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.BlockPos;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

public record EndRewardsSettings(
        List<BlockPos> points,
        int chests,
        Material chestBlock,
        boolean onDragonDeath,
        ParticleSpec appearParticle,
        SoundSpec appearSound) implements EventExtras {

    public static final String POINTS_PATH = "end.points";

    public static EndRewardsSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "end");
        List<BlockPos> points = new ArrayList<>();
        for (String raw : section.getStringList("points")) {
            Optional<BlockPos> pos = BlockPos.parse(raw);
            if (pos.isPresent()) {
                points.add(pos.get());
            } else {
                logger.warning("Неверная точка награды Энда: " + raw);
            }
        }
        return new EndRewardsSettings(List.copyOf(points),
                Math.max(1, section.getInt("chests", 5)),
                Parsers.material(section.getString("chest-block"), Material.ENDER_CHEST, logger, "end.chest-block"),
                section.getBoolean("dragon-death", true),
                Specs.particle(section, "appear-particle", logger),
                Parsers.soundSpec(section, "appear-sound", logger));
    }
}

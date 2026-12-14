package mutestudio.mutestudio.config.event;

import mutestudio.mutestudio.config.Parsers;
import mutestudio.mutestudio.config.Sections;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.logging.Logger;

public record MoneyBeaconSettings(
        Specs.ItemSpec item,
        int limit,
        Material block,
        int payoutInterval,
        int payoutRadius,
        double payoutMax,
        double falloff,
        NavigableMap<Integer, Double> byOnline,
        Specs.SkipRules ignore,
        String payoutMessage,
        boolean flightWarning,
        int flightInterval,
        String flightBlocked,
        String flightAllowed,
        ParticleSpec pulse,
        double finishRadius,
        SoundSpec placeSound,
        SoundSpec finishSound,
        double perOnline,
        Roots roots) implements EventExtras {

    public record Roots(boolean enabled, int delayTicks, int periodTicks, int branches, double length, double spacing,
                        double verticalSpacing, double hangJitter, double yawJitter, int searchUp, int searchDown,
                        Material root, Material flash, Material hidden) {
    }

    private static final double DEFAULT_BASE = 2000;
    private static final int DEFAULT_LIMIT = 10;
    private static final int DEFAULT_INTERVAL = 2;
    private static final int DEFAULT_RADIUS = 25;
    private static final double DEFAULT_MAX = 20000;
    private static final double DEFAULT_FALLOFF = 3;
    private static final int DEFAULT_FLIGHT_INTERVAL = 10;
    private static final double DEFAULT_FINISH_RADIUS = 2;

    public static MoneyBeaconSettings parse(ConfigurationSection root, Logger logger) {
        ConfigurationSection section = Sections.child(root, "beacon");
        ConfigurationSection payout = Sections.child(root, "payout");
        ConfigurationSection flight = Sections.child(payout, "flight");
        ConfigurationSection sounds = Sections.child(section, "sounds");
        TreeMap<Integer, Double> table = new TreeMap<>();
        ConfigurationSection online = Sections.child(payout, "by-online");
        for (String key : online.getKeys(false)) {
            try {
                table.put(Integer.parseInt(key), online.getDouble(key));
            } catch (NumberFormatException exception) {
                logger.warning("Неверный порог онлайна '" + key + "' в payout.by-online");
            }
        }
        if (table.isEmpty()) {
            table.put(0, DEFAULT_BASE);
        }
        return new MoneyBeaconSettings(
                Specs.item(Sections.child(root, "item"), Material.BEACON, logger),
                Math.max(1, section.getInt("limit", DEFAULT_LIMIT)),
                Parsers.material(section.getString("block"), Material.BEACON, logger, "beacon.block"),
                Math.max(1, payout.getInt("interval", DEFAULT_INTERVAL)),
                Math.max(1, payout.getInt("radius", DEFAULT_RADIUS)),
                Math.max(0, payout.getDouble("max", DEFAULT_MAX)),
                Math.max(0, payout.getDouble("falloff", DEFAULT_FALLOFF)),
                Collections.unmodifiableNavigableMap(table),
                Specs.skip(Sections.child(payout, "ignore")),
                payout.getString("message", ""),
                flight.getBoolean("enabled", true),
                Math.max(1, flight.getInt("interval", DEFAULT_FLIGHT_INTERVAL)),
                flight.getString("blocked", ""),
                flight.getString("allowed", ""),
                Specs.particle(section, "pulse", logger),
                Math.max(0, section.getDouble("finish-radius", DEFAULT_FINISH_RADIUS)),
                Parsers.soundSpec(sounds, "place", logger),
                Parsers.soundSpec(sounds, "finish", logger),
                Math.max(0, payout.getDouble("per-online", 0)),
                roots(Sections.child(root, "animation"), logger));
    }

    private static Roots roots(ConfigurationSection section, Logger logger) {
        ConfigurationSection timing = Sections.child(section, "timing");
        ConfigurationSection terrain = Sections.child(section, "terrain");
        ConfigurationSection search = Sections.child(terrain, "ground-search");
        ConfigurationSection materials = Sections.child(section, "materials");
        return new Roots(section.getBoolean("enabled", true),
                Math.max(0, timing.getInt("delay", 19)),
                Math.max(1, timing.getInt("period", 1)),
                Math.max(1, section.getInt("branches", 8)),
                Math.max(1, section.getDouble("length", 12)),
                Math.max(0.1, terrain.getDouble("spacing", 0.6)),
                Math.max(0.1, terrain.getDouble("vertical-spacing", 0.5)),
                Math.max(0, terrain.getDouble("hang-jitter", 0.15)),
                Math.max(0, terrain.getDouble("yaw-jitter", 6.28)),
                Math.max(0, search.getInt("up", 2)),
                Math.max(0, search.getInt("down", 2)),
                Parsers.material(materials.getString("root"), Material.FIRE_CORAL_BLOCK, logger, "animation.materials.root"),
                Parsers.material(materials.getString("flash"), Material.HORN_CORAL_BLOCK, logger, "animation.materials.flash"),
                Parsers.material(materials.getString("hidden"), Material.BLACK_CONCRETE_POWDER, logger, "animation.materials.hidden"));
    }

    public double baseAmount(int online) {
        Map.Entry<Integer, Double> entry = byOnline.floorEntry(online);
        double base = entry == null ? byOnline.firstEntry().getValue() : entry.getValue();
        return Math.max(base, perOnline * online);
    }
}

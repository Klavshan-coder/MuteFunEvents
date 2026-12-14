package mutestudio.mutestudio.config;

import mutestudio.mutestudio.model.SoundSpec;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record MenuSettings(String title, int size, Map<String, MenuItem> items, List<Frame> animation, SoundSpec openSound) {

    private static final int ROW = 9;
    private static final int MAX_ROWS = 6;
    private static final int DEFAULT_ROWS = 5;
    private static final String SET = "show";
    private static final String REMOVE = "hide";
    private static final String SOUND = "sound";
    private static final Pattern SLOT_PATTERN = Pattern.compile("(\\d{1,2})(?:\\s*-\\s*(\\d{1,2}))?");

    public record MenuItem(String id, List<Integer> slots, String material, int amount, String name, List<String> lore,
                           ModelData modelData, List<String> actions) {
    }

    public sealed interface Operation permits SetOperation, RemoveOperation, SoundOperation {
    }

    public record SetOperation(String item, List<Integer> slots) implements Operation {
    }

    public record RemoveOperation(List<Integer> slots) implements Operation {
    }

    public record SoundOperation(SoundSpec sound) implements Operation {
    }

    public record ModelData(List<Float> floats, List<Boolean> flags, List<String> colors, List<String> strings) {

        public boolean empty() {
            return floats.isEmpty() && flags.isEmpty() && colors.isEmpty() && strings.isEmpty();
        }
    }

    public record Frame(int tick, List<Operation> operations) {
    }

    public static MenuSettings parse(YamlConfiguration config, Logger logger, String context) {
        int size = Math.max(1, Math.min(MAX_ROWS, config.getInt("rows", DEFAULT_ROWS))) * ROW;
        Map<String, MenuItem> items = new LinkedHashMap<>();
        ConfigurationSection section = Sections.child(config, "items");
        for (String id : section.getKeys(false)) {
            ConfigurationSection item = Sections.child(section, id);
            String slots = item.contains("slots") ? item.getString("slots", "") : item.getString("slot", "");
            items.put(id, new MenuItem(id,
                    slots(slots, size),
                    item.getString("material", "STONE"),
                    Math.max(1, item.getInt("amount", 1)),
                    item.getString("name", ""),
                    List.copyOf(item.getStringList("lore")),
                    modelData(item),
                    Parsers.lines(item, "action")));
        }
        return new MenuSettings(config.getString("title", ""), size, Map.copyOf(items), frames(config, size, logger, context),
                Parsers.soundSpec(config.getString("open-sound"), logger, context + ".open-sound"));
    }

    private static ModelData modelData(ConfigurationSection item) {
        if (item.isInt("model-data")) {
            return new ModelData(List.of((float) item.getInt("model-data")), List.of(), List.of(), List.of());
        }
        ConfigurationSection section = Sections.child(item, "model-data");
        List<Float> floats = section.getDoubleList("floats").stream().map(Double::floatValue).toList();
        if (floats.isEmpty() && section.isDouble("floats") || section.isInt("floats")) {
            floats = List.of((float) section.getDouble("floats"));
        }
        return new ModelData(floats, section.getBooleanList("flags"), section.getStringList("colors"), section.getStringList("strings"));
    }

    private static List<Frame> frames(YamlConfiguration config, int size, Logger logger, String context) {
        List<Frame> frames = new ArrayList<>();
        for (Map<?, ?> raw : config.getMapList("animation")) {
            int tick = raw.get("tick") instanceof Number number ? Math.max(0, number.intValue()) : 0;
            List<Operation> operations = new ArrayList<>();
            for (String key : List.of(SET, REMOVE, SOUND)) {
                Object value = raw.get(key);
                if (value instanceof List<?> list) {
                    list.forEach(entry -> operation(key, String.valueOf(entry), size, logger, context).ifPresent(operations::add));
                } else if (value != null) {
                    operation(key, String.valueOf(value), size, logger, context).ifPresent(operations::add);
                }
            }
            frames.add(new Frame(tick, List.copyOf(operations)));
        }
        frames.sort(Comparator.comparingInt(Frame::tick));
        return List.copyOf(frames);
    }

    private static Optional<Operation> operation(String key, String value, int size, Logger logger, String context) {
        return switch (key) {
            case SET -> {
                String[] parts = value.trim().split("\\s+", 2);
                yield Optional.of(new SetOperation(parts[0], parts.length > 1 ? slots(parts[1], size) : List.of()));
            }
            case REMOVE -> Optional.of(new RemoveOperation(slots(value, size)));
            default -> Optional.ofNullable(Parsers.soundSpec(value, logger, context + ".animation")).map(SoundOperation::new);
        };
    }

    public static List<Integer> slots(String raw, int size) {
        List<Integer> result = new ArrayList<>();
        for (String part : raw.split(",")) {
            Matcher matcher = SLOT_PATTERN.matcher(part.trim());
            if (!matcher.matches()) {
                continue;
            }
            int from = Integer.parseInt(matcher.group(1));
            int to = matcher.group(2) == null ? from : Integer.parseInt(matcher.group(2));
            for (int slot = Math.min(from, to); slot <= Math.max(from, to); slot++) {
                addSlot(result, slot, size);
            }
        }
        return List.copyOf(result);
    }

    private static void addSlot(List<Integer> result, int slot, int size) {
        if (slot >= 0 && slot < size) {
            result.add(slot);
        }
    }
}

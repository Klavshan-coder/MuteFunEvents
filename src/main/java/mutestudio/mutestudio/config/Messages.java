package mutestudio.mutestudio.config;

import org.bukkit.configuration.file.YamlConfiguration;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public record Messages(Map<MessageKey, List<String>> lines, List<String> voteOrder) {

    private static final String VOTE_ORDER_PATH = "vote.results.order";

    public static Messages parse(YamlConfiguration config, Logger logger) {
        Map<MessageKey, List<String>> result = new EnumMap<>(MessageKey.class);
        for (MessageKey key : MessageKey.values()) {
            if (!config.contains(key.path())) {
                logger.warning("В messages.yml нет сообщения " + key.path());
            }
            result.put(key, Parsers.lines(config, key.path()));
        }
        List<String> order = config.getStringList(VOTE_ORDER_PATH).stream().map(key -> key.toLowerCase(Locale.ROOT)).toList();
        return new Messages(Map.copyOf(result), order);
    }

    public List<String> get(MessageKey key) {
        return lines.getOrDefault(key, List.of());
    }

    public String single(MessageKey key) {
        List<String> value = get(key);
        return value.isEmpty() ? "" : String.join("\n", value);
    }
}

package mutestudio.mutestudio.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Placeholders {

    private Placeholders() {
    }

    public static Map<String, String> of(Object... pairs) {
        if (pairs.length % 2 != 0) {
            throw new IllegalArgumentException("Плейсхолдеры должны идти парами");
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            result.put(String.valueOf(pairs[index]), String.valueOf(pairs[index + 1]));
        }
        return Collections.unmodifiableMap(result);
    }

    public static Map<String, String> merge(Map<String, String> first, Map<String, String> second) {
        Map<String, String> result = new LinkedHashMap<>(first);
        result.putAll(second);
        return Collections.unmodifiableMap(result);
    }

    public static String apply(String raw, Map<String, String> placeholders) {
        if (raw == null || raw.isEmpty() || placeholders.isEmpty() || raw.indexOf('{') < 0) {
            return raw == null ? "" : raw;
        }
        String result = raw;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }
}

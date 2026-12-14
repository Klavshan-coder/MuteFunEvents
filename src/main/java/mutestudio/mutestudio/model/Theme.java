package mutestudio.mutestudio.model;

import java.util.Map;

public record Theme(Map<String, String> colors) {

    public Theme {
        colors = Map.copyOf(colors);
    }
}

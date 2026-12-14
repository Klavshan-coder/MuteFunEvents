package mutestudio.mutestudio.config;

import mutestudio.mutestudio.model.EventType;

import java.util.Map;
import java.util.Optional;

public record Configs(PluginSettings settings, Messages messages,
                      Map<EventType, EventDefinition> events, MenuSettings voteMenu, MenuSettings soulMenu) {

    public Optional<EventDefinition> event(EventType type) {
        return Optional.ofNullable(events.get(type));
    }
}

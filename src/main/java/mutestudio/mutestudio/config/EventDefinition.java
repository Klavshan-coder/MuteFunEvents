package mutestudio.mutestudio.config;

import mutestudio.mutestudio.config.event.EventExtras;

public record EventDefinition(EventSettings settings, EventExtras extras) {
}

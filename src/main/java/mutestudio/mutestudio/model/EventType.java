package mutestudio.mutestudio.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum EventType {
    DEATH_CHEST("death_chest", Kind.SCHEDULED),
    METEOR("meteor", Kind.SCHEDULED),
    BEACON("beacon", Kind.SCHEDULED),
    VOLCANO("volcano", Kind.SCHEDULED),
    GEYSER("geyser", Kind.SCHEDULED),
    MASSACRE("massacre", Kind.SCHEDULED),
    GRAVEYARD("graveyard", Kind.SCHEDULED),
    AIRDROP("airdrop", Kind.PLACED),
    ALTAR("altar", Kind.PLACED),
    MONEY_BEACON("money_beacon", Kind.PLACED),
    MYSTIC_CHEST("mystic_chest", Kind.PLACED),
    END_REWARDS("end_rewards", Kind.TRIGGERED);

    public enum Kind {
        SCHEDULED,
        PLACED,
        TRIGGERED
    }

    private static final String FOLDER = "events/";
    private static final String EXTENSION = ".yml";

    private final String key;
    private final Kind kind;

    EventType(String key, Kind kind) {
        this.key = key;
        this.kind = kind;
    }

    public String key() {
        return key;
    }

    public boolean scheduled() {
        return kind == Kind.SCHEDULED;
    }

    public boolean placed() {
        return kind == Kind.PLACED;
    }

    public String file() {
        return FOLDER + key + EXTENSION;
    }

    public static Optional<EventType> byKey(String key) {
        String normalized = key.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(type -> type.key.equals(normalized)).findFirst();
    }
}

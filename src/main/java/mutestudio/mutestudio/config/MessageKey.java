package mutestudio.mutestudio.config;

public enum MessageKey {
    NO_PERMISSION("commands.no-permission"),
    PLAYER_ONLY("commands.player-only"),
    PLAYER_NOT_FOUND("commands.player-not-found"),
    UNKNOWN_EVENT("commands.unknown-event"),
    EVENT_DISABLED("commands.event-disabled"),
    ALREADY_RUNNING("commands.already-running"),
    EVENT_START_FAILED("commands.start-failed"),
    EVENT_STARTED("commands.started"),
    EVENT_STOPPED("commands.stopped"),
    NOTHING_TO_STOP("commands.nothing-to-stop"),
    RELOAD_SUCCESS("commands.reloaded"),
    RELOAD_FAILED("commands.reload-failed"),
    ITEM_GIVEN("commands.item-given"),
    NOT_PLACEABLE("commands.not-placeable"),
    USAGE("commands.usage"),
    ADMIN_USAGE("commands.admin-usage"),
    LOOT_UNKNOWN_TABLE("loot.unknown-table"),
    LOOT_SAVED("loot.saved"),
    LOOT_EDITOR_TITLE("loot.editor-title"),
    SCHEDULE_HEADER("schedule.header"),
    SCHEDULE_NEXT("schedule.next"),
    SCHEDULE_DISABLED("schedule.disabled"),
    GPS_NO_EVENTS("gps.no-events"),
    GPS_TARGET("gps.target"),
    TELEPORT_NO_EVENTS("teleport.no-events"),
    TELEPORT_COOLDOWN("teleport.cooldown"),
    TELEPORT_FAILED("teleport.failed"),
    TELEPORT_SUCCESS("teleport.success"),
    VOTE_STARTED("vote.started"),
    VOTE_NOT_ACTIVE("vote.inactive"),
    VOTE_ACCEPTED("vote.accepted"),
    VOTE_RESULTS_HEADER("vote.results.header"),
    VOTE_RESULTS_LINE("vote.results.line"),
    VOTE_RESULTS_EMPTY("vote.results.empty"),
    SOULS_NOT_ENOUGH("souls.not-enough"),
    SOULS_EXCHANGED("souls.exchanged"),
    SOULS_EMPTY("souls.empty"),
    MASSACRE_POINT_SAVED("massacre.point-saved"),
    MASSACRE_POINT_FAILED("massacre.point-failed"),
    MASSACRE_COMMAND_BLOCKED("massacre.command-blocked"),
    DEATH_CHEST_POINT_SAVED("death-chest.point-saved"),
    END_POINT_SAVED("end.point-saved"),
    END_POINT_INVALID("end.point-invalid"),
    DEATH_CHEST_POINT_INVALID("death-chest.point-invalid"),
    WRONG_WORLD("placement.wrong-world"),
    TOO_LOW("placement.too-low"),
    TOO_HIGH("placement.too-high"),
    OCCUPIED("placement.occupied"),
    LIMIT_REACHED("placement.limit"),
    CHEST_LOCKED("chest.locked");

    private final String path;

    MessageKey(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }
}

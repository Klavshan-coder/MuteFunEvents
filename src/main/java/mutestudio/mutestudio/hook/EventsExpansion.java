package mutestudio.mutestudio.hook;

import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.VoteManager;
import mutestudio.mutestudio.manager.event.ActiveEvent;
import mutestudio.mutestudio.service.ScheduleService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.TimeFormat;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class EventsExpansion extends PlaceholderExpansion {

    private final Plugin plugin;
    private final EventManager events;
    private final ScheduleService schedule;
    private final VoteManager votes;
    private final TextService text;

    public EventsExpansion(Plugin plugin, EventManager events, ScheduleService schedule, VoteManager votes, TextService text) {
        this.plugin = plugin;
        this.events = events;
        this.schedule = schedule;
        this.votes = votes;
        this.text = text;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "mutefunevents";
    }

    @Override
    public @NotNull String getAuthor() {
        return "klavshan";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        List<ActiveEvent> active = events.activeMain();
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "next" -> schedule.secondsUntilNext().map(TimeFormat::pretty).orElse("-");
            case "next_seconds" -> schedule.secondsUntilNext().map(String::valueOf).orElse("-1");
            case "active_count" -> String.valueOf(active.size());
            case "active" -> active.isEmpty() ? "-" : active.stream()
                    .map(event -> text.plain(event.settings().name())).collect(Collectors.joining(", "));
            case "active_cords" -> active.stream().filter(ActiveEvent::spawned).findFirst()
                    .map(event -> event.placeholders().get("coords")).orElse("-");
            case "active_timer" -> active.stream().findFirst().map(event -> TimeFormat.pretty(event.secondsLeft())).orElse("-");
            case "vote_running" -> String.valueOf(votes.running());
            case "vote_timer" -> votes.running() ? String.valueOf(votes.secondsLeft()) : "0";
            default -> null;
        };
    }
}

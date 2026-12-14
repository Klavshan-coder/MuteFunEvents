package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.config.MenuSettings;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.manager.VoteManager;
import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class VoteMenu extends ConfigMenu {

    private static final String VOTE_ACTION = "vote";

    private final VoteManager votes;
    private final PluginSettings.VoteSettings voteSettings;

    public VoteMenu(Plugin plugin, Player player, VoteManager votes, MenuSettings settings, PluginSettings.VoteSettings voteSettings,
                    TextService text, ItemService items) {
        super(plugin, player, settings, text, items, title(settings, votes));
        this.votes = votes;
        this.voteSettings = voteSettings;
    }

    public UUID viewer() {
        return player.getUniqueId();
    }

    public void render() {
        refresh();
    }

    @Override
    protected Map<String, String> placeholders(MenuSettings.MenuItem item) {
        Optional<EventType> type = eventOf(item);
        boolean chosen = chosen(type);
        return Placeholders.of(
                "votes", type.map(votes::count).orElse(0),
                "vote_color", chosen ? voteSettings.chosenColor() : voteSettings.defaultColor(),
                "vote_status", chosen ? voteSettings.chosenStatus() : voteSettings.emptyStatus(),
                "timer", votes.secondsLeft());
    }

    @Override
    protected boolean glow(MenuSettings.MenuItem item) {
        return chosen(eventOf(item));
    }

    @Override
    protected void handleAction(String action, String argument, MenuSettings.MenuItem item) {
        if (VOTE_ACTION.equals(action)) {
            EventType.byKey(argument).ifPresent(type -> votes.vote(player, type));
        }
    }

    @Override
    protected void closed() {
        votes.closed(this);
    }

    private boolean chosen(Optional<EventType> type) {
        return type.isPresent() && votes.choice(player.getUniqueId()).filter(type.get()::equals).isPresent();
    }

    private static Optional<EventType> eventOf(MenuSettings.MenuItem item) {
        for (String action : item.actions()) {
            String[] parts = action.trim().split("\\s+");
            if (parts.length >= 2 && VOTE_ACTION.equalsIgnoreCase(parts[0])) {
                return EventType.byKey(parts[1]);
            }
        }
        return Optional.empty();
    }

    private static String title(MenuSettings settings, VoteManager votes) {
        return Placeholders.apply(settings.title(), Placeholders.of("seconds", votes.secondsLeft()));
    }
}

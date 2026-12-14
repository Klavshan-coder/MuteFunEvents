package mutestudio.mutestudio.manager;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.EventDefinition;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.menu.VoteMenu;
import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class VoteManager {

    private static final double PERCENT = 100.0;

    private final Plugin plugin;
    private final ConfigManager configs;
    private final TextService text;
    private final EventManager events;
    private final ItemService items;
    private final Map<UUID, EventType> votes = new HashMap<>();
    private final Set<VoteMenu> openMenus = new HashSet<>();
    private boolean running;
    private int secondsLeft;

    public VoteManager(Plugin plugin, ConfigManager configs, TextService text, ItemService items, EventManager events) {
        this.plugin = plugin;
        this.configs = configs;
        this.text = text;
        this.items = items;
        this.events = events;
    }

    public boolean running() {
        return running;
    }

    public int secondsLeft() {
        return secondsLeft;
    }

    public boolean start() {
        PluginSettings.VoteSettings settings = configs.get().settings().vote();
        if (running || !settings.enabled() || candidates().isEmpty()) {
            return false;
        }
        running = true;
        secondsLeft = settings.duration();
        votes.clear();
        text.broadcast(configs.get().messages().get(MessageKey.VOTE_STARTED), Placeholders.of("seconds", secondsLeft));
        return true;
    }

    public boolean open(Player player) {
        if (!running) {
            text.send(player, MessageKey.VOTE_NOT_ACTIVE);
            return false;
        }
        VoteMenu menu = new VoteMenu(plugin, player, this, configs.get().voteMenu(), configs.get().settings().vote(), text, items);
        openMenus.add(menu);
        menu.open();
        return true;
    }

    public void vote(Player player, EventType type) {
        if (!running) {
            text.send(player, MessageKey.VOTE_NOT_ACTIVE);
            return;
        }
        if (!candidates().contains(type)) {
            return;
        }
        if (votes.put(player.getUniqueId(), type) != type) {
            text.send(player, MessageKey.VOTE_ACCEPTED, Placeholders.of("name", eventName(type)));
        }
        refreshMenus();
    }

    public Optional<EventType> choice(UUID player) {
        return Optional.ofNullable(votes.get(player));
    }

    public int count(EventType type) {
        return (int) votes.values().stream().filter(type::equals).count();
    }

    public void closed(VoteMenu menu) {
        openMenus.remove(menu);
    }

    public void forget(UUID player) {
        openMenus.removeIf(menu -> menu.viewer().equals(player));
    }

    public void tick() {
        if (!running) {
            return;
        }
        secondsLeft--;
        if (secondsLeft <= 0) {
            finish();
            return;
        }
        refreshMenus();
    }

    public void cancel() {
        running = false;
        votes.clear();
        new ArrayList<>(openMenus).forEach(VoteMenu::close);
        openMenus.clear();
    }

    public List<EventType> candidates() {
        return events.enabledMainTypes();
    }

    private void finish() {
        running = false;
        List<EventType> candidates = candidates();
        Map<EventType, Integer> counts = new EnumMap<>(EventType.class);
        for (EventType type : votes.values()) {
            if (candidates.contains(type)) {
                counts.merge(type, 1, Integer::sum);
            }
        }
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        broadcastResults(candidates, counts, total);
        new ArrayList<>(openMenus).forEach(VoteMenu::close);
        openMenus.clear();
        votes.clear();
        EventType chosen = total == 0 ? null : weighted(counts, total);
        if (chosen == null) {
            events.startRandom();
            return;
        }
        events.start(chosen).thenAccept(result -> {
            if (result != EventManager.StartResult.STARTED) {
                events.startRandom();
            }
        });
    }

    private void broadcastResults(List<EventType> candidates, Map<EventType, Integer> counts, int total) {
        var messages = configs.get().messages();
        List<String> lines = new ArrayList<>(messages.get(MessageKey.VOTE_RESULTS_HEADER));
        if (total == 0) {
            lines.addAll(messages.get(MessageKey.VOTE_RESULTS_EMPTY));
            text.broadcast(lines, Map.of());
            return;
        }
        List<EventType> order = new ArrayList<>(candidates);
        List<String> fixed = messages.voteOrder();
        if (fixed.isEmpty()) {
            order.sort((first, second) -> Integer.compare(counts.getOrDefault(second, 0), counts.getOrDefault(first, 0)));
        } else {
            order.sort(Comparator.comparingInt(type -> fixed.contains(type.key()) ? fixed.indexOf(type.key()) : fixed.size()));
        }
        String template = messages.single(MessageKey.VOTE_RESULTS_LINE);
        int place = 1;
        for (EventType type : order) {
            int count = counts.getOrDefault(type, 0);
            long percent = Math.round(count * PERCENT / total);
            String name = eventName(type);
            lines.add(Placeholders.apply(template, Placeholders.of(
                    "place", place, "name", name, "votes", count, "percent", percent)));
            place++;
        }
        text.broadcast(lines, Map.of());
    }

    private static EventType weighted(Map<EventType, Integer> counts, int total) {
        int roll = Randoms.between(1, total);
        for (Map.Entry<EventType, Integer> entry : counts.entrySet()) {
            roll -= entry.getValue();
            if (roll <= 0) {
                return entry.getKey();
            }
        }
        return counts.keySet().iterator().next();
    }

    private void refreshMenus() {
        for (VoteMenu menu : List.copyOf(openMenus)) {
            menu.render();
        }
    }

    public String eventName(EventType type) {
        return configs.get().event(type).map(EventDefinition::settings).map(settings -> settings.name()).orElse(type.key());
    }
}

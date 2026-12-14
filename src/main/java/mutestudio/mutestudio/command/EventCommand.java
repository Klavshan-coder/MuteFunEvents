package mutestudio.mutestudio.command;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.EventDefinition;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.config.event.AirdropSettings;
import mutestudio.mutestudio.config.event.AltarSettings;
import mutestudio.mutestudio.config.event.MassacreSettings;
import mutestudio.mutestudio.config.event.MoneyBeaconSettings;
import mutestudio.mutestudio.config.event.MysticChestSettings;
import mutestudio.mutestudio.config.event.Specs;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.VoteManager;
import mutestudio.mutestudio.manager.event.ActiveEvent;
import mutestudio.mutestudio.menu.LootEditorMenu;
import mutestudio.mutestudio.menu.SoulMenu;
import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.LootService;
import mutestudio.mutestudio.service.PointService;
import mutestudio.mutestudio.service.ScheduleService;
import mutestudio.mutestudio.service.TeleportService;
import mutestudio.mutestudio.service.TextService;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.TimeFormat;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class EventCommand implements TabExecutor {

    private static final int TARGET_DISTANCE = 6;
    private static final int MAX_GIVE_AMOUNT = 64;
    private static final List<String> PLAYER_COMMANDS = List.of("list", "delay", "gps", "tp", "rtp", "vote");
    private static final List<String> ADMIN_COMMANDS = List.of("start", "stop", "forcevote", "give", "loot", "souls",
            "massacre", "adrez", "chestpoint", "deathchest", "endpoint", "startvote", "reload");

    private final Plugin plugin;
    private final ConfigManager configs;
    private final TextService text;
    private final ItemService items;
    private final LootService loot;
    private final EventManager events;
    private final VoteManager votes;
    private final ScheduleService schedule;
    private final TeleportService teleport;
    private final PointService points;
    private final BooleanSupplier reloader;

    public EventCommand(Plugin plugin, ConfigManager configs, TextService text, ItemService items, LootService loot, EventManager events,
                        VoteManager votes, ScheduleService schedule, TeleportService teleport, PointService points, BooleanSupplier reloader) {
        this.plugin = plugin;
        this.configs = configs;
        this.text = text;
        this.items = items;
        this.loot = loot;
        this.events = events;
        this.votes = votes;
        this.schedule = schedule;
        this.teleport = teleport;
        this.points = points;
        this.reloader = reloader;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        PluginSettings.Permissions permissions = configs.get().settings().permissions();
        if (!sender.hasPermission(permissions.use())) {
            text.send(sender, MessageKey.NO_PERMISSION);
            return true;
        }
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        if (ADMIN_COMMANDS.contains(sub) && !sender.hasPermission(permissions.admin())) {
            text.send(sender, MessageKey.NO_PERMISSION);
            return true;
        }
        switch (sub) {
            case "list", "delay" -> list(sender);
            case "gps" -> withPlayer(sender, player -> gps(player, args));
            case "tp", "rtp" -> withPlayer(sender, teleport::teleport);
            case "vote" -> withPlayer(sender, votes::open);
            case "start" -> start(sender, args);
            case "stop" -> stop(sender, args);
            case "forcevote", "startvote" -> startVote(sender);
            case "give" -> give(sender, args);
            case "loot" -> lootEditor(sender, args);
            case "souls" -> souls(sender, args);
            case "massacre", "adrez" -> massacrePoint(sender, args);
            case "chestpoint", "deathchest" -> deathChestPoint(sender);
            case "endpoint" -> endPoint(sender);
            case "reload" -> text.send(sender, reloader.getAsBoolean() ? MessageKey.RELOAD_SUCCESS : MessageKey.RELOAD_FAILED);
            default -> usage(sender);
        }
        return true;
    }

    private void usage(CommandSender sender) {
        text.send(sender, MessageKey.USAGE);
        if (sender.hasPermission(configs.get().settings().permissions().admin())) {
            text.send(sender, MessageKey.ADMIN_USAGE);
        }
    }

    private void withPlayer(CommandSender sender, Consumer<Player> action) {
        if (sender instanceof Player player) {
            action.accept(player);
        } else {
            text.send(sender, MessageKey.PLAYER_ONLY);
        }
    }

    private void list(CommandSender sender) {
        text.send(sender, MessageKey.SCHEDULE_HEADER);
        int index = 1;
        for (ActiveEvent event : events.active()) {
            if (event.finished() || !event.settings().listed() || event.statusLines().isEmpty()) {
                continue;
            }
            Map<String, String> values = Placeholders.merge(event.placeholders(), Placeholders.of("index", index++));
            text.send(sender, event.statusLines(), values);
        }
        if (!events.activeMain().isEmpty()) {
            return;
        }
        Optional<Long> next = schedule.secondsUntilNext();
        if (next.isPresent()) {
            text.send(sender, MessageKey.SCHEDULE_NEXT, Placeholders.of("time", TimeFormat.pretty(next.get()), "seconds", next.get()));
        } else {
            text.send(sender, MessageKey.SCHEDULE_DISABLED);
        }
    }

    private void gps(Player player, String[] args) {
        PluginSettings.GpsSettings gps = configs.get().settings().gps();
        if (args.length >= 4 && gps.enabled()) {
            try {
                Location point = new Location(player.getWorld(), Double.parseDouble(args[1]), Double.parseDouble(args[2]), Double.parseDouble(args[3]));
                pointCompass(player, point, Placeholders.of("x", point.getBlockX(), "y", point.getBlockY(), "z", point.getBlockZ(),
                        "coords", point.getBlockX() + " " + point.getBlockY() + " " + point.getBlockZ(), "name", ""));
                return;
            } catch (NumberFormatException exception) {
                text.send(player, MessageKey.GPS_NO_EVENTS);
                return;
            }
        }
        Optional<ActiveEvent> nearest = events.activeMain().stream()
                .filter(event -> event.settings().gps() && event.spawned())
                .filter(event -> event.center().map(center -> center.getWorld().equals(player.getWorld())).orElse(false))
                .min(Comparator.comparingDouble(event -> event.center().orElseThrow().distanceSquared(player.getLocation())));
        if (!gps.enabled() || nearest.isEmpty()) {
            text.send(player, MessageKey.GPS_NO_EVENTS);
            return;
        }
        ActiveEvent event = nearest.get();
        pointCompass(player, event.center().orElseThrow(), event.placeholders());
    }

    private void pointCompass(Player player, Location point, Map<String, String> values) {
        player.setCompassTarget(point);
        String command = configs.get().settings().gps().command();
        if (!command.isBlank()) {
            player.performCommand(Placeholders.apply(command, values));
        }
        text.send(player, MessageKey.GPS_TARGET, values);
    }

    private void start(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender);
            return;
        }
        Optional<EventType> type = "random".equalsIgnoreCase(args[1]) ? Optional.empty() : EventType.byKey(args[1]);
        if (type.isEmpty() && !"random".equalsIgnoreCase(args[1])) {
            text.send(sender, MessageKey.UNKNOWN_EVENT, Placeholders.of("event", args[1]));
            return;
        }
        var future = type.map(events::start).orElseGet(events::startRandom);
        future.thenAccept(result -> {
            MessageKey key = switch (result) {
                case STARTED -> MessageKey.EVENT_STARTED;
                case DISABLED -> MessageKey.EVENT_DISABLED;
                case ALREADY_ACTIVE -> MessageKey.ALREADY_RUNNING;
                case FAILED -> MessageKey.EVENT_START_FAILED;
            };
            text.send(sender, key, Placeholders.of("event", args[1]));
        });
    }

    private void stop(CommandSender sender, String[] args) {
        if (args.length < 2 || "all".equalsIgnoreCase(args[1])) {
            boolean stopped = events.stopAll();
            votes.cancel();
            text.send(sender, stopped ? MessageKey.EVENT_STOPPED : MessageKey.NOTHING_TO_STOP, Placeholders.of("event", "all"));
            return;
        }
        Optional<EventType> type = EventType.byKey(args[1]);
        if (type.isEmpty()) {
            text.send(sender, MessageKey.UNKNOWN_EVENT, Placeholders.of("event", args[1]));
            return;
        }
        text.send(sender, events.stop(type.get()) ? MessageKey.EVENT_STOPPED : MessageKey.NOTHING_TO_STOP, Placeholders.of("event", args[1]));
    }

    private void startVote(CommandSender sender) {
        text.send(sender, votes.start() ? MessageKey.EVENT_STARTED : MessageKey.EVENT_START_FAILED, Placeholders.of("event", "vote"));
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender);
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            text.send(sender, MessageKey.PLAYER_NOT_FOUND, Placeholders.of("player", args[1]));
            return;
        }
        Optional<EventType> type = EventType.byKey(args[2]);
        if (type.isEmpty()) {
            text.send(sender, MessageKey.UNKNOWN_EVENT, Placeholders.of("event", args[2]));
            return;
        }
        Optional<EventDefinition> definition = configs.get().event(type.get());
        Optional<Specs.ItemSpec> spec = definition.flatMap(EventCommand::itemSpec);
        if (!type.get().placed() || spec.isEmpty()) {
            text.send(sender, MessageKey.NOT_PLACEABLE, Placeholders.of("event", args[2]));
            return;
        }
        String rarityId = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : PluginSettings.RANDOM_RARITY;
        int amount = args.length > 4 ? parseAmount(args[4]) : 1;
        PluginSettings settings = configs.get().settings();
        Rarity rarity = settings.rarities().getOrDefault(rarityId, settings.rarity(PluginSettings.RANDOM_RARITY));
        Material material = spec.get().material();
        if (definition.get().extras() instanceof MysticChestSettings mystic) {
            material = mystic.rarityMaterials().getOrDefault(rarityId, mystic.rarityMaterials().getOrDefault(PluginSettings.DEFAULT_RARITY, material));
        }
        ItemStack item = items.miniEventItem(type.get(), spec.get(), material, rarityId, amount,
                Placeholders.of("rarity", rarity.name(), "stars", rarity.stars()));
        target.getInventory().addItem(item).values().forEach(leftover -> target.getWorld().dropItemNaturally(target.getLocation(), leftover));
        text.send(sender, MessageKey.ITEM_GIVEN, Placeholders.of("player", target.getName(), "event", definition.get().settings().name(), "amount", amount));
    }

    private static Optional<Specs.ItemSpec> itemSpec(EventDefinition definition) {
        return switch (definition.extras()) {
            case AirdropSettings airdrop -> Optional.of(airdrop.item());
            case AltarSettings altar -> Optional.of(altar.item());
            case MoneyBeaconSettings beacon -> Optional.of(beacon.item());
            case MysticChestSettings mystic -> Optional.of(mystic.item());
            default -> Optional.empty();
        };
    }

    private void lootEditor(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            text.send(sender, MessageKey.PLAYER_ONLY);
            return;
        }
        if (args.length < 2 || !loot.editableTables().contains(args[1].toLowerCase(Locale.ROOT))) {
            text.send(sender, MessageKey.LOOT_UNKNOWN_TABLE, Placeholders.of("tables", String.join(", ", loot.editableTables())));
            return;
        }
        new LootEditorMenu(args[1].toLowerCase(Locale.ROOT), loot, text, configs.get().messages().single(MessageKey.LOOT_EDITOR_TITLE)).open(player);
    }

    private void souls(CommandSender sender, String[] args) {
        Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : sender instanceof Player player ? player : null;
        if (target == null) {
            text.send(sender, args.length > 1 ? MessageKey.PLAYER_NOT_FOUND : MessageKey.PLAYER_ONLY, Placeholders.of("player", args.length > 1 ? args[1] : ""));
            return;
        }
        new SoulMenu(plugin, target, configs.get().soulMenu(), text, items, loot).open();
    }

    private void massacrePoint(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            text.send(sender, MessageKey.PLAYER_ONLY);
            return;
        }
        if (args.length < 3 || !"point".equalsIgnoreCase(args[1])) {
            usage(sender);
            return;
        }
        Optional<MassacreSettings.Tier> tier = MassacreSettings.Tier.byKey(args[2]);
        if (tier.isEmpty()) {
            text.send(player, MessageKey.MASSACRE_POINT_FAILED, Placeholders.of("error", args[2]));
            return;
        }
        UUID id = player.getUniqueId();
        String tierName = configs.get().event(EventType.MASSACRE).map(EventDefinition::extras)
                .filter(MassacreSettings.class::isInstance).map(MassacreSettings.class::cast)
                .map(massacre -> massacre.tierNames().get(tier.get())).orElse(tier.get().key());
        points.addMassacrePoint(tier.get(), player.getLocation()).whenComplete((count, error) -> reply(id, error,
                () -> Placeholders.of("key", tierName + " #" + count), MessageKey.MASSACRE_POINT_SAVED, MessageKey.MASSACRE_POINT_FAILED));
    }

    private void deathChestPoint(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            text.send(sender, MessageKey.PLAYER_ONLY);
            return;
        }
        Block block = player.getTargetBlockExact(TARGET_DISTANCE);
        if (block == null || block.getType().isAir()) {
            text.send(player, MessageKey.DEATH_CHEST_POINT_INVALID);
            return;
        }
        UUID id = player.getUniqueId();
        points.addDeathChestPoint(block).whenComplete((point, error) -> reply(id, error,
                () -> Placeholders.of("point", point), MessageKey.DEATH_CHEST_POINT_SAVED, MessageKey.DEATH_CHEST_POINT_INVALID));
    }

    private void endPoint(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            text.send(sender, MessageKey.PLAYER_ONLY);
            return;
        }
        Block block = player.getTargetBlockExact(TARGET_DISTANCE);
        if (block == null || block.getType().isAir()) {
            text.send(player, MessageKey.END_POINT_INVALID);
            return;
        }
        UUID id = player.getUniqueId();
        points.addEndPoint(block).whenComplete((point, error) -> reply(id, error,
                () -> Placeholders.of("point", point), MessageKey.END_POINT_SAVED, MessageKey.END_POINT_INVALID));
    }

    private void reply(UUID id, Throwable error, Supplier<Map<String, String>> values, MessageKey success, MessageKey failure) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Player player = plugin.getServer().getPlayer(id);
            if (player == null) {
                return;
            }
            if (error == null) {
                text.send(player, success, values.get());
            } else {
                text.send(player, failure, Placeholders.of("error", String.valueOf(error.getMessage())));
            }
        });
    }

    private static int parseAmount(String raw) {
        try {
            return Math.max(1, Math.min(MAX_GIVE_AMOUNT, Integer.parseInt(raw)));
        } catch (NumberFormatException exception) {
            return 1;
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String @NotNull [] args) {
        boolean admin = sender.hasPermission(configs.get().settings().permissions().admin());
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(PLAYER_COMMANDS);
            if (admin) {
                options.addAll(ADMIN_COMMANDS);
            }
        } else if (admin) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (args.length == 2) {
                switch (sub) {
                    case "start" -> {
                        options.add("random");
                        Arrays.stream(EventType.values()).filter(type -> !type.placed()).map(EventType::key).forEach(options::add);
                    }
                    case "stop" -> {
                        options.add("all");
                        Arrays.stream(EventType.values()).map(EventType::key).forEach(options::add);
                    }
                    case "give", "souls" -> Bukkit.getOnlinePlayers().forEach(player -> options.add(player.getName()));
                    case "loot" -> options.addAll(loot.editableTables());
                    case "massacre", "adrez" -> options.add("point");
                    default -> {
                    }
                }
            } else if (args.length == 3 && "give".equals(sub)) {
                Arrays.stream(EventType.values()).filter(EventType::placed).map(EventType::key).forEach(options::add);
            } else if (args.length == 3 && ("massacre".equals(sub) || "adrez".equals(sub))) {
                Arrays.stream(MassacreSettings.Tier.values()).map(MassacreSettings.Tier::key).forEach(options::add);
            } else if (args.length == 4 && "give".equals(sub)) {
                options.addAll(configs.get().settings().rarities().keySet());
            }
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}

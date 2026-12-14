package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.MessageKey;
import mutestudio.mutestudio.hook.PlaceholderHook;
import mutestudio.mutestudio.model.Theme;
import mutestudio.mutestudio.util.Placeholders;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextService {

    private static final Pattern THEME_PLACEHOLDER = Pattern.compile("%mutethemes_([a-z0-9_]+)%", Pattern.CASE_INSENSITIVE);
    private static final Pattern SECTION_HEX = Pattern.compile("§x((?:§[0-9a-fA-F]){6})");
    private static final Pattern TAG_WITH_ARGUMENTS = Pattern.compile("<(gradient|transition|color|colour|c|shadow)(:[^<>]+)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARGUMENT_HEX = Pattern.compile("(?:&|§)#([0-9a-fA-F]{6})");
    private static final Pattern LEGACY_HEX = Pattern.compile("[&§]#([0-9a-fA-F]{6})");
    private static final Pattern LEGACY_CODE = Pattern.compile("[&§]([0-9a-fk-orA-FK-OR])");
    private static final Map<Character, String> LEGACY_TAGS = Map.ofEntries(
            Map.entry('0', "<black>"), Map.entry('1', "<dark_blue>"), Map.entry('2', "<dark_green>"),
            Map.entry('3', "<dark_aqua>"), Map.entry('4', "<dark_red>"), Map.entry('5', "<dark_purple>"),
            Map.entry('6', "<gold>"), Map.entry('7', "<gray>"), Map.entry('8', "<dark_gray>"),
            Map.entry('9', "<blue>"), Map.entry('a', "<green>"), Map.entry('b', "<aqua>"),
            Map.entry('c', "<red>"), Map.entry('d', "<light_purple>"), Map.entry('e', "<yellow>"),
            Map.entry('f', "<white>"), Map.entry('k', "<obf>"), Map.entry('l', "<b>"),
            Map.entry('m', "<st>"), Map.entry('n', "<u>"), Map.entry('o', "<i>"), Map.entry('r', "<reset>"));

    private final ConfigManager configs;
    private final PlaceholderHook placeholders;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public TextService(ConfigManager configs, PlaceholderHook placeholders) {
        this.configs = configs;
        this.placeholders = placeholders;
    }

    public String resolve(Player viewer, String raw, Map<String, String> values) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String prepared = Placeholders.apply(raw, values);
        prepared = placeholders.apply(viewer, prepared);
        return applyThemeFallback(prepared);
    }

    public Component component(Player viewer, String raw, Map<String, String> values) {
        String resolved = resolve(viewer, raw, values);
        if (resolved.isEmpty()) {
            return Component.empty();
        }
        return miniMessage.deserialize(toMini(resolved));
    }

    public Component component(String raw, Map<String, String> values) {
        return component(null, raw, values);
    }

    public Component item(Player viewer, String raw, Map<String, String> values) {
        return component(viewer, raw, values).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public List<Component> itemLines(Player viewer, List<String> lines, Map<String, String> values) {
        List<Component> result = new ArrayList<>(lines.size());
        for (String line : lines) {
            for (String part : Placeholders.apply(line, values).split("\n", -1)) {
                result.add(item(viewer, part, values));
            }
        }
        return result;
    }

    public Material material(Player viewer, String raw, Material fallback) {
        String resolved = resolve(viewer, raw, Map.of()).trim();
        Material material = Material.matchMaterial(resolved.toUpperCase(Locale.ROOT));
        return material == null || !material.isItem() ? fallback : material;
    }

    public void send(CommandSender sender, String raw, Map<String, String> values) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        Player player = sender instanceof Player online ? online : null;
        sender.sendMessage(component(player, raw, values));
    }

    public void send(CommandSender sender, List<String> lines, Map<String, String> values) {
        for (String line : lines) {
            send(sender, line, values);
        }
    }

    public void send(CommandSender sender, MessageKey key, Map<String, String> values) {
        send(sender, configs.get().messages().get(key), values);
    }

    public void send(CommandSender sender, MessageKey key) {
        send(sender, key, Map.of());
    }

    public void broadcast(List<String> lines, Map<String, String> values) {
        broadcast(Bukkit.getOnlinePlayers(), lines, values);
        send(Bukkit.getConsoleSender(), lines, values);
    }

    public void broadcast(Collection<? extends Player> players, List<String> lines, Map<String, String> values) {
        for (Player player : players) {
            send(player, lines, values);
        }
    }

    public String legacy(Component component) {
        return LegacyComponentSerializer.legacySection().serialize(component);
    }

    public String plain(String raw) {
        return PlainTextComponentSerializer.plainText().serialize(component(raw, Map.of()));
    }

    private String applyThemeFallback(String text) {
        if (text.indexOf('%') < 0) {
            return text;
        }
        Theme theme = configs.get().settings().theme();
        Matcher matcher = THEME_PLACEHOLDER.matcher(text);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            String value = theme.colors().getOrDefault(matcher.group(1).toLowerCase(Locale.ROOT), "");
            matcher.appendReplacement(builder, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    public static String toMini(String text) {
        String converted = sectionHexToAmpersand(text);
        converted = fixTagArguments(converted);
        return legacyToMini(converted);
    }

    private static String sectionHexToAmpersand(String text) {
        if (text.indexOf('§') < 0) {
            return text;
        }
        Matcher matcher = SECTION_HEX.matcher(text);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(builder, "&#" + matcher.group(1).replace("§", ""));
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    private static String fixTagArguments(String text) {
        if (text.indexOf('<') < 0) {
            return text;
        }
        Matcher matcher = TAG_WITH_ARGUMENTS.matcher(text);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            String arguments = ARGUMENT_HEX.matcher(matcher.group(2)).replaceAll("#$1");
            matcher.appendReplacement(builder, Matcher.quoteReplacement("<" + matcher.group(1) + arguments + ">"));
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    public static String legacyToMini(String text) {
        if (text.indexOf('&') < 0 && text.indexOf('§') < 0) {
            return text;
        }
        String converted = LEGACY_HEX.matcher(text).replaceAll("<#$1>");
        Matcher code = LEGACY_CODE.matcher(converted);
        StringBuilder builder = new StringBuilder();
        while (code.find()) {
            char symbol = Character.toLowerCase(code.group(1).charAt(0));
            code.appendReplacement(builder, Matcher.quoteReplacement(LEGACY_TAGS.getOrDefault(symbol, "")));
        }
        code.appendTail(builder);
        return builder.toString();
    }
}

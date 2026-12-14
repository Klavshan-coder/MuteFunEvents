package mutestudio.mutestudio.hook;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class PlaceholderHook {

    private static final String PLUGIN_NAME = "PlaceholderAPI";

    private final boolean available;

    public PlaceholderHook() {
        this.available = Bukkit.getPluginManager().isPluginEnabled(PLUGIN_NAME);
    }

    public boolean available() {
        return available;
    }

    public String apply(Player player, String text) {
        if (!available || player == null || text.indexOf('%') < 0) {
            return text;
        }
        return PlaceholderAPI.setPlaceholders(player, text);
    }
}

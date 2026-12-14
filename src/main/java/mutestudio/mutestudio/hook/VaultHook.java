package mutestudio.mutestudio.hook;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class VaultHook {

    private static final String PLUGIN_NAME = "Vault";

    private final Economy economy;
    private final DecimalFormat format;

    public VaultHook() {
        this.economy = Bukkit.getPluginManager().isPluginEnabled(PLUGIN_NAME) ? lookup() : null;
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.ROOT);
        symbols.setGroupingSeparator(' ');
        this.format = new DecimalFormat("#,##0.##", symbols);
    }

    private static Economy lookup() {
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        return provider == null ? null : provider.getProvider();
    }

    public boolean available() {
        return economy != null;
    }

    public boolean deposit(Player player, double amount) {
        if (economy == null || amount <= 0) {
            return false;
        }
        return economy.depositPlayer(player, amount).transactionSuccess();
    }

    public String format(double amount) {
        return format.format(amount);
    }
}

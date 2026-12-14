package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.event.EndRewardsSettings;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.model.EventType;
import org.bukkit.entity.EnderDragon;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

public final class DragonListener implements Listener {

    private final ConfigManager configs;
    private final EventManager events;

    public DragonListener(ConfigManager configs, EventManager events) {
        this.configs = configs;
        this.events = events;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDragonDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof EnderDragon)) {
            return;
        }
        boolean enabled = configs.get().event(EventType.END_REWARDS)
                .map(definition -> definition.extras() instanceof EndRewardsSettings settings && settings.onDragonDeath())
                .orElse(false);
        if (enabled) {
            events.start(EventType.END_REWARDS);
        }
    }
}

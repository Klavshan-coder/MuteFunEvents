package mutestudio.mutestudio.listener;

import mutestudio.mutestudio.service.EntityTracker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;

public final class MobListener implements Listener {

    private final EntityTracker entities;

    public MobListener(EntityTracker entities) {
        this.entities = entities;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        entities.owner(event.getEntity()).ifPresent(owner -> owner.onEntityDeath(event));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        entities.owner(event.getEntity()).ifPresent(owner -> owner.onEntityDamaged(event.getEntity()));
    }
}

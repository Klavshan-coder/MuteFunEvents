package mutestudio.mutestudio.service;

import mutestudio.mutestudio.manager.event.ActiveEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class EntityTracker {

    private final ItemService items;
    private final Map<UUID, ActiveEvent> owners = new HashMap<>();

    public EntityTracker(ItemService items) {
        this.items = items;
    }

    public void track(Entity entity, ActiveEvent owner) {
        items.markEntity(entity);
        entity.setPersistent(false);
        owners.put(entity.getUniqueId(), owner);
    }

    public void untrack(UUID entity) {
        owners.remove(entity);
    }

    public Optional<ActiveEvent> owner(Entity entity) {
        return Optional.ofNullable(owners.get(entity.getUniqueId()));
    }

    public void removeLeftovers() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (items.isEventEntity(entity) && !owners.containsKey(entity.getUniqueId())) {
                    entity.remove();
                }
            }
        }
    }

    public boolean isLeftover(Entity entity) {
        return items.isEventEntity(entity) && !owners.containsKey(entity.getUniqueId());
    }
}

package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.hook.VaultHook;
import mutestudio.mutestudio.hook.WorldEditHook;
import mutestudio.mutestudio.hook.WorldGuardHook;
import mutestudio.mutestudio.service.BlockRecoveryService;
import mutestudio.mutestudio.service.ChestService;
import mutestudio.mutestudio.service.EntityTracker;
import mutestudio.mutestudio.service.ItemService;
import mutestudio.mutestudio.service.LocationService;
import mutestudio.mutestudio.service.LootService;
import mutestudio.mutestudio.service.TextService;
import org.bukkit.plugin.Plugin;

public record EventContext(
        Plugin plugin,
        ConfigManager configs,
        TextService text,
        ItemService items,
        LootService loot,
        ChestService chests,
        WorldEditHook schematics,
        WorldGuardHook regions,
        VaultHook economy,
        BlockRecoveryService blocks,
        LocationService locations,
        EntityTracker entities) {
}

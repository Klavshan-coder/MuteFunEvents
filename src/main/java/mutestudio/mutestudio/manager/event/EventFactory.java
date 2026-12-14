package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventDefinition;
import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.AirdropSettings;
import mutestudio.mutestudio.config.event.AltarSettings;
import mutestudio.mutestudio.config.event.BeaconSettings;
import mutestudio.mutestudio.config.event.DeathChestSettings;
import mutestudio.mutestudio.config.event.EndRewardsSettings;
import mutestudio.mutestudio.config.event.GeyserSettings;
import mutestudio.mutestudio.config.event.GraveyardSettings;
import mutestudio.mutestudio.config.event.MassacreSettings;
import mutestudio.mutestudio.config.event.MeteorSettings;
import mutestudio.mutestudio.config.event.MoneyBeaconSettings;
import mutestudio.mutestudio.config.event.MysticChestSettings;
import mutestudio.mutestudio.config.event.VolcanoSettings;
import mutestudio.mutestudio.model.Rarity;
import org.bukkit.Location;

import java.util.UUID;

public final class EventFactory {

    private final EventContext ctx;

    public EventFactory(EventContext ctx) {
        this.ctx = ctx;
    }

    public ActiveEvent createMain(EventDefinition definition, Rarity rarity) {
        EventSettings settings = definition.settings();
        return switch (definition.extras()) {
            case DeathChestSettings extra -> new DeathChestEvent(ctx, settings, extra, rarity);
            case MeteorSettings extra -> new MeteorEvent(ctx, settings, extra, rarity);
            case BeaconSettings extra -> new BeaconEvent(ctx, settings, extra, rarity);
            case VolcanoSettings extra -> new VolcanoEvent(ctx, settings, extra, rarity);
            case GeyserSettings extra -> new GeyserEvent(ctx, settings, extra, rarity);
            case MassacreSettings extra -> new MassacreEvent(ctx, settings, extra, rarity);
            case GraveyardSettings extra -> new GraveyardEvent(ctx, settings, extra, rarity);
            case EndRewardsSettings extra -> new EndRewardsEvent(ctx, settings, extra, rarity);
            default -> throw new IllegalArgumentException("Ивент " + settings.type().key() + " запускается предметом");
        };
    }

    public ActiveEvent createMini(EventDefinition definition, Rarity rarity, Location placed, UUID placer) {
        EventSettings settings = definition.settings();
        return switch (definition.extras()) {
            case AirdropSettings extra -> new AirdropEvent(ctx, settings, extra, rarity, placed, placer);
            case AltarSettings extra -> new AltarEvent(ctx, settings, extra, rarity, placed, placer);
            case MoneyBeaconSettings extra -> new MoneyBeaconEvent(ctx, settings, extra, rarity, placed, placer);
            case MysticChestSettings extra -> new MysticChestEvent(ctx, settings, extra, rarity, placed, placer);
            default -> throw new IllegalArgumentException("Ивент " + settings.type().key() + " не запускается предметом");
        };
    }
}

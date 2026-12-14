package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.DeathChestSettings;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public final class DeathChestEvent extends ActiveEvent {

    private static final int PARTICLE_PERIOD_TICKS = 2;
    private static final int TICKS_PER_SECOND = 20;
    private static final int CHEST_PROTECTION_RADIUS = 1;

    private final DeathChestSettings extra;
    private DeathChestSettings.ChestPoint point;
    private long particleTick;

    public DeathChestEvent(EventContext ctx, EventSettings settings, DeathChestSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    @Override
    protected CompletableFuture<Optional<Location>> resolveLocation() {
        if (extra.points().isEmpty()) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        point = Randoms.pick(extra.points());
        return CompletableFuture.completedFuture(point.pos().toLocation());
    }

    @Override
    protected boolean spawn(Location target) {
        Block block = target.getBlock();
        if (extra.restoreBlock()) {
            placeBlock(block, point.data());
        } else {
            block.setBlockData(point.data(), false);
        }
        addChest(block.getLocation(), false);
        setCenter(block.getLocation().add(0.5, 0.5, 0.5));
        setProtectedArea(Cuboid.around(block.getLocation(), CHEST_PROTECTION_RADIUS));
        DeathChestSettings.Arena arena = extra.arena();
        if (arena.enabled()) {
            createRegion(new Cuboid(arena.world(),
                    Math.min(arena.from().getBlockX(), arena.to().getBlockX()),
                    Math.min(arena.from().getBlockY(), arena.to().getBlockY()),
                    Math.min(arena.from().getBlockZ(), arena.to().getBlockZ()),
                    Math.max(arena.from().getBlockX(), arena.to().getBlockX()),
                    Math.max(arena.from().getBlockY(), arena.to().getBlockY()),
                    Math.max(arena.from().getBlockZ(), arena.to().getBlockZ())),
                    settings.placement().regionFlags(), EVENT_REGION_PRIORITY, arena.region().isBlank() ? "" : "_" + arena.region());
        }
        Location base = block.getLocation();
        repeat(1L, PARTICLE_PERIOD_TICKS, () -> {
            particleTick += PARTICLE_PERIOD_TICKS;
            if (phase() == Stage.COUNTDOWN) {
                Effects.circle(base, extra.ring(), particleTick);
            }
        });
        repeat(1L, (long) extra.ambientPeriod() * TICKS_PER_SECOND, () -> {
            Location center = base.clone();
            Effects.spawn(extra.ambientSmoke(), center);
            Effects.spawn(extra.ambientSouls(), center);
        });
        return true;
    }

    @Override
    protected void onSecond(Stage phase, int secondsLeft) {
        DeathChestSettings.Aura near = extra.aura();
        if (!near.enabled()) {
            return;
        }
        center().ifPresent(center -> {
            for (Player player : playersAround(center, near.radius())) {
                player.addPotionEffect(new PotionEffect(near.effect(), near.seconds() * TICKS_PER_SECOND, near.amplifier(), true, false));
            }
        });
    }

    @Override
    protected Location hologramBase() {
        return center().map(location -> location.getBlock().getLocation()).orElse(null);
    }
}

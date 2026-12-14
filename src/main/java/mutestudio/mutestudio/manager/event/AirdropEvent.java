package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.AirdropSettings;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AirdropEvent extends PlacedEvent {

    private static final int SIGNAL_PERIOD_TICKS = 5;
    private static final int TICKS_PER_SECOND = 20;
    private static final float CRATE_SIZE = 1f;
    private static final double SIGNAL_STEP = 3.0;
    private static final double DEBRIS_SPEED = 0.25;

    private final AirdropSettings extra;
    private BukkitTask signal;
    private boolean falling;
    private EventChest chest;
    private int cooledAt = -1;
    private int secondsActive;

    public AirdropEvent(EventContext ctx, EventSettings settings, AirdropSettings extra, Rarity rarity, Location placed, UUID placer) {
        super(ctx, settings, rarity, placed, placer);
        this.extra = extra;
    }

    @Override
    protected boolean spawnMini(Location target) {
        BlockData torch = Material.REDSTONE_TORCH.createBlockData();
        if (torch instanceof Lightable lightable) {
            lightable.setLit(false);
        }
        placeBlock(target.getBlock(), torch);
        later(Math.max(1, extra.litDelayTicks()), () -> {
            BlockData lit = Material.REDSTONE_TORCH.createBlockData();
            placeBlock(target.getBlock(), lit);
            Effects.play(extra.calledSound(), target);
        });
        Location origin = target.clone().add(0.5, 1, 0.5);
        int[] step = {0};
        signal = repeat(Math.max(1, extra.throwDelayTicks()), SIGNAL_PERIOD_TICKS, () -> {
            step[0]++;
            double height = step[0] % (extra.fallHeight() / SIGNAL_STEP) * SIGNAL_STEP;
            Effects.spawn(extra.signalParticle(), origin.clone().add(0, height, 0));
        });
        return true;
    }

    @Override
    protected void onSecond(Stage phase, int secondsLeft) {
        int lead = Math.max(extra.fallLeadSeconds(), (extra.fallTicks() + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND);
        if (phase == Stage.COUNTDOWN && !falling && secondsLeft <= lead) {
            startFall();
        }
        if (phase == Stage.ACTIVE) {
            secondsActive++;
            if (chest != null && !chest.unlocked() && secondsActive >= extra.itemAddSeconds()) {
                chest.unlock();
                Effects.play(extra.itemAddSound(), chest.location().add(0.5, 0.5, 0.5));
            }
            if (chest != null && cooledAt < 0 && secondsActive >= extra.itemAddSeconds() + extra.coolSeconds()) {
                cooledAt = secondsActive;
                ctx.chests().reveal(chest);
            }
        }
    }

    @Override
    protected void onPhase(Stage phase) {
        if (phase == Stage.ACTIVE && !falling) {
            startFall();
        }
    }

    private void startFall() {
        falling = true;
        Location ground = placed();
        Location top = ground.clone().add(0.5, extra.fallHeight(), 0.5);
        BlockDisplay crate = Effects.blockDisplay(top, extra.crateBlock(), CRATE_SIZE);
        track(crate);
        double perTick = (double) extra.fallHeight() / extra.fallTicks();
        int[] ticks = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = repeat(1L, 1L, () -> {
            ticks[0]++;
            if (!crate.isValid() || ticks[0] >= extra.fallTicks()) {
                task[0].cancel();
                untrack(crate);
                crate.remove();
                land(ground);
                return;
            }
            Location next = crate.getLocation().subtract(0, perTick, 0);
            crate.teleport(next);
            if (ticks[0] % SIGNAL_PERIOD_TICKS == 0 && next.getWorld() != null) {
                next.getWorld().spawnParticle(Particle.CLOUD, next, 2, 0.3, 0.1, 0.3, 0.01);
            }
        });
    }

    private void land(Location ground) {
        if (signal != null) {
            signal.cancel();
        }
        placeBlock(ground.getBlock(), extra.crateBlock().createBlockData());
        Location center = ground.clone().add(0.5, 0.5, 0.5);
        Effects.spawn(extra.landingParticle(), center);
        Effects.play(extra.landingSound(), center);
        Effects.debris(center, List.of(extra.debrisBlock()), extra.debrisCount(), DEBRIS_SPEED, extra.debrisSpread());
        ItemStack cooling = ctx.items().build(extra.coolingItem(), 1, Map.of());
        chest = extra.coolSeconds() > 0 ? addCoolingChest(ground, cooling) : addChest(ground, false);
        if (phase() == Stage.ACTIVE && extra.itemAddSeconds() <= secondsActive) {
            chest.unlock();
        }
    }

    @Override
    protected boolean unlockOnActive() {
        return extra.itemAddSeconds() <= 0;
    }
}

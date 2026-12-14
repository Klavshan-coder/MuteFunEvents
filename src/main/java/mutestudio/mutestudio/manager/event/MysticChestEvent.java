package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.MysticChestSettings;
import mutestudio.mutestudio.model.ParticleSpec;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.SoundSpec;
import mutestudio.mutestudio.model.Stage;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.entity.Firework;
import org.bukkit.inventory.meta.FireworkMeta;

import java.util.List;
import java.util.UUID;

public final class MysticChestEvent extends PlacedEvent {

    private static final int PARTICLE_PERIOD_TICKS = 2;

    private final MysticChestSettings extra;
    private long particleTick;
    private boolean placedChest;

    public MysticChestEvent(EventContext ctx, EventSettings settings, MysticChestSettings extra, Rarity rarity, Location placed, UUID placer) {
        super(ctx, settings, rarity, placed, placer);
        this.extra = extra;
    }

    @Override
    protected boolean spawnMini(Location target) {
        addChest(target, false);
        later(Math.max(1, extra.appearDelayTicks()), () -> {
            placeBlock(target.getBlock(), extra.chestBlock().createBlockData());
            placedChest = true;
            burst(Stage.COUNTDOWN);
            for (SoundSpec sound : extra.appearSounds()) {
                sound.play(target);
            }
            firework(target);
        });
        repeat(1L, PARTICLE_PERIOD_TICKS, () -> {
            particleTick += PARTICLE_PERIOD_TICKS;
            if (placedChest) {
                Effects.circle(target, extra.rings().get(phase()), particleTick);
            }
        });
        return true;
    }

    @Override
    protected void onPhase(Stage phase) {
        if (phase == Stage.ACTIVE) {
            burst(phase);
            center().ifPresent(center -> Effects.play(extra.openSound(), center));
        }
        if (phase == Stage.CLEANUP) {
            burst(phase);
            center().ifPresent(center -> Effects.play(extra.vanishSound(), center));
        }
    }

    @Override
    protected void onCleanup() {
        if (placedChest && settings.times().duration(Stage.CLEANUP) == 0) {
            burst(Stage.CLEANUP);
            Effects.play(extra.vanishSound(), placed());
        }
    }

    @Override
    protected Location hologramBase() {
        return placed();
    }

    private void burst(Stage phase) {
        List<ParticleSpec> particles = extra.bursts().getOrDefault(phase, List.of());
        Effects.all(placed(), particles);
    }

    private void firework(Location target) {
        if (!extra.fireworkEnabled() || extra.fireworkEffects().isEmpty() || target.getWorld() == null) {
            return;
        }
        Location at = target.clone().add(0.5, extra.fireworkHeight(), 0.5);
        Firework firework = target.getWorld().spawn(at, Firework.class, spawned -> {
            FireworkMeta meta = spawned.getFireworkMeta();
            for (FireworkEffect effect : extra.fireworkEffects()) {
                meta.addEffect(effect);
            }
            meta.setPower(extra.fireworkPower());
            spawned.setFireworkMeta(meta);
            spawned.setPersistent(false);
        });
        track(firework);
        later(1L, firework::detonate);
    }
}

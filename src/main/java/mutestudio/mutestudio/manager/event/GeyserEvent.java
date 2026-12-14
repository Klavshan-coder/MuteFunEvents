package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.GeyserSettings;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.SoundSpec;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class GeyserEvent extends StructureEvent {

    private static final double VENT_LIFT = 1.2;
    private static final int STEAM_PERIOD_TICKS = 4;
    private static final int TICKS_PER_SECOND = 20;

    private enum State { IDLE, STEAM, SPOUT, COOL }

    private static final class Vent {
        private final Block block;
        private final Material idle;
        private int budget;
        private int nextAt;
        private State state = State.IDLE;
        private int stateEndsAt;
        private int spoutLeft;
        private int nextItemAt;

        private Vent(Block block, Material idle, int budget, int nextAt) {
            this.block = block;
            this.idle = idle;
            this.budget = budget;
            this.nextAt = nextAt;
        }

        private Location mouth() {
            return block.getLocation().add(0.5, VENT_LIFT, 0.5);
        }
    }

    private final GeyserSettings extra;
    private final List<Vent> vents = new ArrayList<>();
    private int tick;
    private int lastStartAt = Integer.MIN_VALUE / 2;
    private boolean running;
    private boolean done;
    private boolean finaleShown;

    public GeyserEvent(EventContext ctx, EventSettings settings, GeyserSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    @Override
    protected Set<Material> markerMaterials() {
        return Set.of(extra.ventBlock());
    }

    @Override
    protected boolean unlockOnActive() {
        return !extra.lockUntilDone();
    }

    @Override
    protected boolean afterPaste(Cuboid area) {
        Set<Block> found = new HashSet<>(markers(extra.ventBlock()));
        center().ifPresent(center -> found.addAll(searchVents(center)));
        if (found.isEmpty()) {
            center().ifPresent(center -> found.add(center.getBlock()));
        }
        for (Block block : found) {
            Material idle = extra.idleBlocks().isEmpty() ? block.getType() : Randoms.pick(extra.idleBlocks());
            block.setType(idle, false);
            vents.add(new Vent(block, idle, Randoms.between(extra.capacityMin(), extra.capacityMax()), 0));
        }
        repeat(1L, STEAM_PERIOD_TICKS * 2L, () -> vents.forEach(vent -> Effects.spawn(extra.lava(), vent.mouth())));
        return true;
    }

    private List<Block> searchVents(Location center) {
        List<Block> result = new ArrayList<>();
        World world = center.getWorld();
        int radius = extra.searchRadius();
        if (world == null || radius <= 0) {
            return result;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    Block block = world.getBlockAt(center.getBlockX() + dx, center.getBlockY() + dy, center.getBlockZ() + dz);
                    if (block.getType() == extra.ventBlock() && bounds().contains(block.getLocation())) {
                        result.add(block);
                    }
                }
            }
        }
        return result;
    }

    @Override
    protected void onPhase(Stage phase) {
        if (phase == Stage.ACTIVE && !running) {
            running = true;
            for (Vent vent : vents) {
                vent.nextAt = extra.firstDelayTicks() + jittered(Randoms.between(0, extra.pauseMin()) * TICKS_PER_SECOND);
            }
            repeat(1L, 1L, this::geyserTick);
        }
        if (phase == Stage.CLEANUP) {
            finale();
        }
    }

    private int jittered(int ticks) {
        double factor = 1 + Randoms.between(-extra.gapJitter(), extra.gapJitter());
        return (int) Math.max(1, Math.round(ticks * factor));
    }

    private void geyserTick() {
        if (done) {
            return;
        }
        tick++;
        boolean drained = true;
        for (Vent vent : vents) {
            switch (vent.state) {
                case IDLE -> {
                    if (vent.budget > 0 && tick >= vent.nextAt && tick - lastStartAt >= extra.cooldownTicks()) {
                        startSteam(vent);
                    }
                }
                case STEAM -> steamTick(vent);
                case SPOUT -> spoutTick(vent);
                case COOL -> coolTick(vent);
            }
            if (vent.budget > 0 || vent.state != State.IDLE) {
                drained = false;
            }
        }
        if (drained) {
            done = true;
            unlockChests();
            if (extra.stopWhenEmpty()) {
                finale();
            }
        }
    }

    private void startSteam(Vent vent) {
        lastStartAt = tick;
        vent.state = State.STEAM;
        vent.stateEndsAt = tick + extra.steamTicks();
        vent.block.setType(extra.activeBlock(), false);
    }

    private void steamTick(Vent vent) {
        if (tick % STEAM_PERIOD_TICKS == 0) {
            Effects.spawn(extra.steam(), vent.mouth());
            if (extra.bubbleSound() != null && Randoms.chance(extra.bubbleChance())) {
                extra.bubbleSound().play(vent.mouth());
            }
        }
        if (tick >= vent.stateEndsAt) {
            vent.state = State.SPOUT;
            vent.spoutLeft = Math.min(vent.budget, Randoms.between(extra.rewardMin(), extra.rewardMax()));
            vent.nextItemAt = tick;
            Effects.spawn(extra.burst(), vent.mouth());
            Effects.play(extra.ejectSound(), vent.mouth());
        }
    }

    private void spoutTick(Vent vent) {
        if (tick < vent.nextItemAt) {
            return;
        }
        if (vent.spoutLeft <= 0 || vent.budget <= 0) {
            vent.state = State.COOL;
            vent.stateEndsAt = tick + extra.coolTicks();
            return;
        }
        vent.spoutLeft--;
        vent.budget--;
        vent.nextItemAt = tick + extra.itemTicks();
        Effects.play(extra.spoutSound(), vent.mouth());
        for (ItemStack item : ctx.loot().generate(rarity.id(), 1)) {
            Vector velocity = Effects.randomHorizontal(Randoms.between(0, extra.spread()))
                    .setY(Randoms.between(extra.liftMin(), extra.liftMax()));
            launchItem(vent.mouth(), item, velocity, extra.trail());
        }
    }

    private void coolTick(Vent vent) {
        if (tick % STEAM_PERIOD_TICKS == 0) {
            Effects.spawn(extra.steam(), vent.mouth());
        }
        if (tick >= vent.stateEndsAt) {
            vent.block.setType(vent.idle, false);
            vent.state = State.IDLE;
            vent.nextAt = tick + jittered(Randoms.between(extra.pauseMin(), extra.pauseMax()) * TICKS_PER_SECOND);
        }
    }

    @Override
    protected void onCleanup() {
        for (Vent vent : vents) {
            if (vent.block.getType() == extra.activeBlock()) {
                vent.block.setType(vent.idle, false);
            }
        }
    }

    private void finale() {
        if (finaleShown || !extra.finaleEnabled()) {
            return;
        }
        finaleShown = true;
        center().ifPresent(center -> {
            Location at = center.clone().add(0.5, 1, 0.5);
            Effects.all(at, extra.finaleParticles());
            List<SoundSpec> sounds = extra.finaleSounds();
            for (int index = 0; index < sounds.size(); index++) {
                SoundSpec sound = sounds.get(index);
                later((long) index * extra.finaleDelayTicks() + 1, () -> sound.play(at));
            }
        });
    }
}

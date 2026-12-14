package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.VolcanoSettings;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Randoms;
import mutestudio.mutestudio.util.TimeFormat;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class VolcanoEvent extends StructureEvent {

    private static final double CRATER_LIFT = 1.0;
    private static final int TICKS_PER_SECOND = 20;
    private static final int SPARKS_PER_ROUND = 16;
    private static final double FULL_CIRCLE = Math.PI * 2;
    private static final float BOMB_SIZE = 0.9f;
    private static final double TIMER_HEIGHT = 1.2;

    private final VolcanoSettings extra;
    private final List<Location> vents = new ArrayList<>();
    private final List<double[]> columns = new ArrayList<>();
    private Location crater;
    private Location launchPoint;
    private int secondsInPhase;
    private int nextWaveAt;
    private int waveEndsAt;
    private boolean erupted;
    private boolean finaleStarted;
    private boolean finaleShown;

    public VolcanoEvent(EventContext ctx, EventSettings settings, VolcanoSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    @Override
    protected Set<Material> markerMaterials() {
        return Set.of(extra.craterBlock(), extra.launchBlock());
    }

    @Override
    protected boolean afterPaste(Cuboid area) {
        crater = highest(markers(extra.craterBlock()), CRATER_LIFT)
                .orElseGet(() -> center().orElseThrow().clone().add(0.5, area.maxY() - area.minY(), 0.5));
        launchPoint = highest(markers(extra.launchBlock()), 0.5).orElse(crater);
        markers(extra.launchBlock()).forEach(block -> block.setType(Material.AIR, false));
        findVents();
        repeat(1L, extra.ambientTicks(), this::ambient);
        scheduleMood();
        return true;
    }

    private static Optional<Location> highest(List<Block> blocks, double lift) {
        Block top = null;
        for (Block block : blocks) {
            if (top == null || block.getY() > top.getY()) {
                top = block;
            }
        }
        return Optional.ofNullable(top).map(block -> block.getLocation().add(0.5, lift, 0.5));
    }

    private void findVents() {
        VolcanoSettings.Smoke smoke = extra.smoke();
        World world = crater.getWorld();
        if (world == null) {
            return;
        }
        if (!smoke.ventMaterials().isEmpty()) {
            int radius = smoke.ventRadius();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    for (int dy = -smoke.ventDown(); dy <= smoke.ventUp(); dy++) {
                        Block block = world.getBlockAt(crater.getBlockX() + dx, crater.getBlockY() + dy, crater.getBlockZ() + dz);
                        if (!smoke.ventMaterials().contains(block.getType())) {
                            continue;
                        }
                        if (smoke.onlySurface() && !block.getRelative(BlockFace.UP).getType().isAir()) {
                            continue;
                        }
                        vents.add(block.getLocation().add(0.5, 1 + smoke.ventYOffset(), 0.5));
                    }
                }
            }
        }
        if (vents.isEmpty()) {
            int radius = smoke.fallbackRadius();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    vents.add(crater.clone().add(dx, smoke.ventYOffset(), dz));
                }
            }
        }
    }

    private void ambient() {
        VolcanoSettings.Smoke smoke = extra.smoke();
        if (smoke.particle() != null && !vents.isEmpty()) {
            while (columns.size() < smoke.columns()) {
                Location vent = Randoms.pick(vents);
                columns.add(new double[]{vent.getX(), vent.getY(), vent.getZ(), Randoms.between(smoke.lifeMin(), smoke.lifeMax())});
            }
            for (double[] column : columns) {
                column[0] += Randoms.between(smoke.xMin(), smoke.xMax());
                column[1] += smoke.yStep();
                column[2] += Randoms.between(smoke.zMin(), smoke.zMax());
                column[3] -= extra.ambientTicks();
                smoke.particle().spawn(new Location(crater.getWorld(), column[0], column[1], column[2]));
            }
            columns.removeIf(column -> column[3] <= 0);
        }
        Effects.spawn(extra.ash(), crater);
    }

    private void scheduleMood() {
        if (extra.moodSound() == null) {
            return;
        }
        long delay = Math.round(Randoms.between(extra.moodMin(), extra.moodMax()) * TICKS_PER_SECOND);
        later(delay, () -> {
            Effects.play(extra.moodSound(), crater);
            scheduleMood();
        });
    }

    @Override
    protected Location hologramBase() {
        return crater;
    }

    @Override
    protected void onPhase(Stage phase) {
        secondsInPhase = 0;
        if (phase == Stage.COUNTDOWN) {
            Effects.play(extra.warningSound(), crater);
        }
        if (phase == Stage.ACTIVE) {
            erupted = true;
            nextWaveAt = extra.eruption().delay();
            waveEndsAt = Integer.MAX_VALUE;
            Effects.play(extra.eruptionSound(), crater);
        }
        if (phase == Stage.CLEANUP) {
            startFinale();
        }
    }

    @Override
    protected void onSecond(Stage phase, int secondsLeft) {
        secondsInPhase++;
        if (secondsInPhase % extra.ambientSoundInterval() == 1) {
            Effects.play(extra.ambientSound(), crater);
        }
        if (phase != Stage.ACTIVE || finaleStarted) {
            return;
        }
        if (extra.finale().enabled() && secondsLeft <= extra.finale().beforeEnd()) {
            startFinale();
            return;
        }
        eruptionTick();
    }

    private void eruptionTick() {
        VolcanoSettings.Eruption eruption = extra.eruption();
        if (secondsInPhase < nextWaveAt) {
            return;
        }
        if (eruption.waveLength() > 0) {
            if (waveEndsAt == Integer.MAX_VALUE) {
                waveEndsAt = secondsInPhase + eruption.waveLength();
                Effects.play(extra.warningSound(), crater);
            }
            if (secondsInPhase >= waveEndsAt) {
                nextWaveAt = secondsInPhase + Randoms.between(eruption.gapMin(), eruption.gapMax());
                waveEndsAt = Integer.MAX_VALUE;
                return;
            }
        }
        if ((secondsInPhase - nextWaveAt) % eruption.interval() == 0) {
            blast();
        }
    }

    @Override
    protected void onCleanup() {
        if (erupted && !finaleShown && extra.finale().enabled()) {
            explode(launchPoint.clone().add(0, extra.finale().blastHeight(), 0));
        }
    }

    private void blast() {
        Effects.play(extra.eruptionSound(), crater);
        int amount = Randoms.between(extra.eruption().minItems(), extra.eruption().maxItems());
        for (ItemStack item : ctx.loot().generate(rarity.id(), amount)) {
            Vector velocity = Effects.randomHorizontal(Randoms.between(0, extra.launchSpread()))
                    .setY(Randoms.between(extra.liftMin(), extra.liftMax()))
                    .multiply(extra.launchPower());
            launchItem(launchPoint, item, velocity, extra.trail());
        }
    }

    private void startFinale() {
        if (finaleStarted || !extra.finale().enabled()) {
            return;
        }
        finaleStarted = true;
        VolcanoSettings.Finale finale = extra.finale();
        Location start = launchPoint.clone();
        BlockDisplay bomb = Effects.cube(start, Material.TNT, BOMB_SIZE, new Vector());
        track(bomb);
        TextDisplay timer = start.getWorld().spawn(start.clone().add(0, TIMER_HEIGHT, 0), TextDisplay.class, display -> {
            display.setBillboard(Display.Billboard.CENTER);
            display.setPersistent(false);
            display.setTeleportDuration(1);
        });
        track(timer);
        Vector drift = Effects.randomHorizontal(finale.spawnSpread());
        double targetY = start.getY() + finale.height();
        int fuseTicks = (int) Math.round(finale.fuse() * TICKS_PER_SECOND);
        Location position = start.clone();
        int[] age = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = repeat(1L, 1L, () -> {
            age[0]++;
            if (position.getY() < targetY) {
                position.add(drift).add(0, finale.spawnUp(), 0);
            }
            if (bomb.isValid()) {
                bomb.teleport(position);
            }
            if (timer.isValid()) {
                timer.teleport(position.clone().add(0, TIMER_HEIGHT, 0));
                int left = Math.max(0, (fuseTicks - age[0] + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND);
                timer.text(ctx.text().component(finale.timerColor() + TimeFormat.pretty(left), Map.of()));
            }
            if (age[0] >= fuseTicks) {
                task[0].cancel();
                untrack(bomb);
                untrack(timer);
                bomb.remove();
                timer.remove();
                explode(position.clone().add(0, finale.blastHeight(), 0));
                afterWaves();
            }
        });
    }

    private void explode(Location at) {
        if (finaleShown) {
            return;
        }
        finaleShown = true;
        VolcanoSettings.Finale finale = extra.finale();
        Effects.play(finale.sound(), at);
        Effects.all(at, finale.centerParticles());
        center().ifPresent(base -> Effects.all(base.clone().add(0.5, 0.5, 0.5), finale.groundParticles()));
        if (finale.debrisParticle() != null && !finale.debrisBlocks().isEmpty()) {
            int perMaterial = Math.max(1, finale.debrisCount() / finale.debrisBlocks().size());
            for (Material material : finale.debrisBlocks()) {
                finale.debrisParticle().spawn(at, perMaterial, new ItemStack(material));
            }
        } else {
            Effects.debris(at, finale.debrisBlocks(), finale.debrisCount(), finale.debrisSpeed());
        }
        sparks(at);
    }

    private void sparks(Location at) {
        VolcanoSettings.Sparks sparks = extra.finale().sparks();
        if (sparks.particle() == null || isFinished()) {
            return;
        }
        int total = sparks.count() * SPARKS_PER_ROUND;
        for (int index = 0; index < total; index++) {
            double angle = FULL_CIRCLE * index / SPARKS_PER_ROUND;
            Vector velocity = new Vector(Math.cos(angle), Randoms.between(0.2, 1.0), Math.sin(angle)).normalize().multiply(sparks.power());
            simulate(at, velocity, new Motion(sparks.drag(), sparks.gravity(), sparks.fallSpeed(), 0, 0), sparks.lifetimeTicks(),
                    sparks.particle()::spawn, () -> {
                    });
        }
    }

    private boolean isFinished() {
        return finished() || phase() == Stage.REMOVING;
    }

    private void afterWaves() {
        VolcanoSettings.Finale finale = extra.finale();
        long delay = Math.round(finale.afterWaveDelay() * TICKS_PER_SECOND);
        for (int wave = 1; wave <= finale.afterWaves(); wave++) {
            later(wave * delay, this::blast);
        }
        if (finale.stopEvent()) {
            long stopAt = finale.afterWaves() * delay + Math.round(finale.stopDelay() * TICKS_PER_SECOND);
            later(Math.max(1, stopAt), this::finishEarly);
        }
    }
}

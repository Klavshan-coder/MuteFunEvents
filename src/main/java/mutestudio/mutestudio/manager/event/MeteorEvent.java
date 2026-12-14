package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.MeteorSettings;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class MeteorEvent extends StructureEvent {

    private static final double FULL_CIRCLE = Math.PI * 2;
    private static final int TICKS_PER_SECOND = 20;

    private final MeteorSettings extra;
    private final List<Rock> rocks = new ArrayList<>();
    private boolean launched;
    private boolean breaking;

    private record Rock(Location location, List<BlockDisplay> cubes) {
    }

    public MeteorEvent(EventContext ctx, EventSettings settings, MeteorSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    @Override
    protected Set<Material> markerMaterials() {
        return extra.impactBlocks();
    }

    @Override
    protected void onPhase(Stage phase) {
        boolean launchNow = phase == Stage.COUNTDOWN || phase == Stage.ACTIVE && settings.times().countdown() == 0;
        if (launchNow && !launched) {
            launched = true;
            launchAll();
        }
        if (phase == Stage.ACTIVE) {
            startBreaking();
        }
    }

    @Override
    protected void onSecond(Stage phase, int secondsLeft) {
        if (phase == Stage.COUNTDOWN && secondsLeft <= breakLeadSeconds()) {
            startBreaking();
        }
    }

    private int breakLeadSeconds() {
        int steps = Math.max(1, extra.breaking().sequence().size());
        return (int) Math.ceil((double) steps * extra.breaking().stepTicks() / TICKS_PER_SECOND);
    }

    private void launchAll() {
        List<Location> targets = new ArrayList<>();
        for (Material marker : extra.impactBlocks()) {
            for (Block block : markers(marker)) {
                targets.add(block.getLocation().add(0.5, 0.5, 0.5));
            }
        }
        if (targets.isEmpty()) {
            center().ifPresent(center -> targets.add(center.clone().add(0.5, 1, 0.5)));
        }
        if (targets.isEmpty()) {
            return;
        }
        int amount = extra.fixedCount() ? extra.fixedAmount() : Randoms.between(extra.countMin(), extra.countMax());
        for (int index = 0; index < amount; index++) {
            Location target = targets.get(index % targets.size());
            later((long) index * extra.fall().intervalTicks() + 1, () -> launch(target));
        }
    }

    private List<BlockDisplay> buildBody(Location at) {
        MeteorSettings.Body body = extra.body();
        float cube = body.pitch() * body.size();
        double step = body.pitch();
        int range = (int) Math.ceil(body.edgeRadius() / step);
        List<BlockDisplay> cubes = new ArrayList<>();
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    double distance = Math.sqrt(x * x + y * y + z * z) * step;
                    boolean core = distance <= body.coreRadius();
                    boolean edge = !core && distance <= body.edgeRadius() && Randoms.chance(body.edgeChance());
                    if (!core && !edge) {
                        continue;
                    }
                    Vector offset = new Vector(x, y, z).multiply(step * body.size());
                    BlockDisplay display = Effects.cube(at, Randoms.pick(extra.blocks()), cube, offset);
                    track(display);
                    cubes.add(display);
                }
            }
        }
        return cubes;
    }

    private void launch(Location target) {
        MeteorSettings.Fall fall = extra.fall();
        Vector horizontal = Effects.randomHorizontal(Randoms.between(fall.tiltMin(), fall.tiltMax()));
        Vector direction = horizontal.add(new Vector(0, 1, 0)).normalize();
        Location start = target.clone().add(direction.clone().multiply(fall.height()));
        List<BlockDisplay> body = buildBody(start);
        Vector step = target.toVector().subtract(start.toVector()).normalize().multiply(fall.speed());
        double totalDistance = start.distance(target);
        int maxTicks = fall.maxSeconds() * TICKS_PER_SECOND;
        Location position = start.clone();
        double[] travelled = {0};
        int[] age = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = repeat(1L, 1L, () -> {
            age[0]++;
            travelled[0] += fall.speed();
            boolean arrived = travelled[0] >= totalDistance || age[0] >= maxTicks;
            if (arrived) {
                position.setX(target.getX());
                position.setY(target.getY());
                position.setZ(target.getZ());
            } else {
                position.add(step);
            }
            body.forEach(cube -> {
                if (cube.isValid()) {
                    cube.teleport(position);
                }
            });
            Location trail = position.clone().add(0, extra.visuals().trailHeight(), 0);
            Effects.spawn(extra.visuals().trailFire(), trail);
            Effects.spawn(extra.visuals().trailSmoke(), trail);
            if (arrived) {
                task[0].cancel();
                impact(target, body);
            }
        });
    }

    private void impact(Location target, List<BlockDisplay> body) {
        MeteorSettings.Visuals visuals = extra.visuals();
        Effects.spawn(visuals.blast(), target);
        Effects.spawn(visuals.smoke(), target);
        Effects.spawn(visuals.sparks(), target);
        Effects.play(extra.impactSound(), target);
        for (int index = 0; index < visuals.cloudRepeat(); index++) {
            later(index + 1L, () -> Effects.spawn(visuals.cloud(), target));
        }
        if (extra.maxDamage() > 0) {
            for (Player player : playersAround(target, extra.impactRadius())) {
                double distance = player.getLocation().distance(target);
                double damage = extra.maxDamage() * (1 - distance / extra.impactRadius());
                if (damage > 0) {
                    player.damage(damage);
                }
            }
        }
        rocks.add(new Rock(target.clone(), body));
        if (breaking) {
            breakRock(rocks.get(rocks.size() - 1));
        }
    }

    private void startBreaking() {
        if (breaking) {
            return;
        }
        breaking = true;
        List.copyOf(rocks).forEach(this::breakRock);
    }

    private void breakRock(Rock rock) {
        MeteorSettings.Breaking breakSettings = extra.breaking();
        List<Material> sequence = breakSettings.sequence();
        for (int index = 0; index < sequence.size(); index++) {
            Material material = sequence.get(index);
            later((long) index * breakSettings.stepTicks() + 1, () -> breakStep(rock, material));
        }
        later((long) sequence.size() * breakSettings.stepTicks() + 1, () -> shatter(rock));
    }

    private void breakStep(Rock rock, Material material) {
        rock.cubes().forEach(cube -> {
            if (cube.isValid()) {
                cube.setBlock(material.createBlockData());
            }
        });
        Location at = rock.location().clone().subtract(0.5, 0.5, 0.5);
        Effects.all(at, extra.visuals().breakStep());
        Effects.play(extra.breakSound(), rock.location());
        burstGlass(rock.location());
    }

    private void burstGlass(Location origin) {
        MeteorSettings.Glass glass = extra.breaking().glass();
        if (glass.count() <= 0) {
            return;
        }
        Location start = origin.clone().add(0, glass.height(), 0);
        Effects.play(extra.shardsSound(), origin);
        for (int index = 0; index < glass.count(); index++) {
            double angle = FULL_CIRCLE * index / glass.count();
            Vector velocity = new Vector(Math.cos(angle) * glass.speed(), glass.lift(), Math.sin(angle) * glass.speed());
            shard(start, glass.material(), velocity, new Motion(glass.drag(), 0, 0, 0, 0), glass.lifetimeTicks());
        }
    }

    private void burstMagma(Location origin) {
        MeteorSettings.Magma magma = extra.breaking().magma();
        Location start = origin.clone().add(0, magma.height(), 0);
        int amount = Math.max(1, extra.breaking().glass().count());
        for (int index = 0; index < amount; index++) {
            Vector velocity = Effects.randomHorizontal(Randoms.between(magma.speedMin(), magma.speedMax()))
                    .add(new Vector(Randoms.between(-magma.spread(), magma.spread()) * magma.speedMax(),
                            magma.burstHeight() * magma.speedMax(), Randoms.between(-magma.spread(), magma.spread()) * magma.speedMax()));
            shard(start, magma.material(), velocity,
                    new Motion(magma.drag(), 0, 0, magma.fallStartTicks(), magma.fallSpeed()), magma.lifetimeTicks());
        }
    }

    private void shard(Location start, Material material, Vector velocity, Motion motion, int lifetime) {
        MeteorSettings.Visuals visuals = extra.visuals();
        BlockDisplay display = Effects.cube(start, material, 0.25f, new Vector());
        track(display);
        Effects.spawn(visuals.shardSpawn(), start);
        simulate(start, velocity, motion, lifetime, position -> {
            if (display.isValid()) {
                display.teleport(position);
            }
            Effects.spawn(visuals.shardFly(), position);
        }, () -> {
            Effects.spawn(visuals.shardFall(), display.getLocation());
            untrack(display);
            display.remove();
        });
    }

    private void shatter(Rock rock) {
        MeteorSettings.Visuals visuals = extra.visuals();
        Location origin = rock.location();
        Material material = rock.cubes().stream().filter(BlockDisplay::isValid)
                .map(cube -> cube.getBlock().getMaterial()).findFirst().orElse(Material.MAGMA_BLOCK);
        rock.cubes().forEach(cube -> {
            untrack(cube);
            cube.remove();
        });
        burstMagma(origin);
        if (visuals.shatter() != null) {
            int perStep = Math.max(1, visuals.shatter().amount() / visuals.shatterSteps());
            ItemStack data = new ItemStack(material.isItem() ? material : Material.MAGMA_BLOCK);
            for (int stepIndex = 0; stepIndex < visuals.shatterSteps(); stepIndex++) {
                later(stepIndex + 1L, () -> visuals.shatter().spawn(origin, perStep, data));
            }
        }
        finaleRods(origin);
        finaleRings(origin);
        Effects.spawn(visuals.sparkle(), origin);
        dropLoot(origin);
    }

    private void finaleRods(Location origin) {
        MeteorSettings.Rods rods = extra.visuals().rods();
        if (rods.particle() == null) {
            return;
        }
        for (int line = 0; line < rods.lines(); line++) {
            Vector direction = Effects.randomHorizontal(1).setY(Randoms.between(0.2, 1.0)).normalize();
            Location point = origin.clone();
            for (int index = 0; index < rods.points(); index++) {
                point.add(direction.clone().multiply(Randoms.between(rods.stepMin(), rods.stepMax())));
                point.add(Randoms.between(-rods.jitter(), rods.jitter()) * 0.1, Randoms.between(-rods.jitter(), rods.jitter()) * 0.1,
                        Randoms.between(-rods.jitter(), rods.jitter()) * 0.1);
                rods.particle().spawn(point);
            }
        }
    }

    private void finaleRings(Location origin) {
        MeteorSettings.Rings rings = extra.visuals().rings();
        if (rings.particle() == null) {
            return;
        }
        for (int ring = 0; ring < rings.count(); ring++) {
            double radius = Randoms.between(rings.radiusMin(), rings.radiusMax());
            double angle = Randoms.between(0, FULL_CIRCLE);
            Location point = origin.clone().add(Math.cos(angle) * radius, Randoms.between(rings.yMin(), rings.yMax()), Math.sin(angle) * radius);
            rings.particle().spawn(point);
        }
    }

    private void dropLoot(Location origin) {
        if (!Randoms.chance(extra.dropChance())) {
            return;
        }
        for (ItemStack stack : ctx.loot().generate(rarity.id(), 1)) {
            Vector velocity = new Vector(Randoms.between(-extra.dropSpread(), extra.dropSpread()), extra.dropLift(),
                    Randoms.between(-extra.dropSpread(), extra.dropSpread()));
            launchItem(origin.clone().add(0, 0.5, 0), stack, velocity, extra.itemTrail());
        }
    }
}

package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.MoneyBeaconSettings;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;

public final class MoneyBeaconEvent extends PlacedEvent {

    private static final double FULL_CIRCLE = Math.PI * 2;
    private static final float ROOT_SIZE = 0.3f;
    private static final double ROOT_LIFT = 0.15;
    private static final long FLASH_TICKS = 4;

    private static final long MILLIS_PER_SECOND = 1000L;
    private static final int PULSE_PERIOD_TICKS = 10;

    private final MoneyBeaconSettings extra;
    private final Map<UUID, Long> lastWarning = new HashMap<>();
    private final List<BlockDisplay> rootSegments = new ArrayList<>();
    private int secondsActive;

    public MoneyBeaconEvent(EventContext ctx, EventSettings settings, MoneyBeaconSettings extra, Rarity rarity, Location placed, UUID placer) {
        super(ctx, settings, rarity, placed, placer);
        this.extra = extra;
    }

    @Override
    protected boolean spawnMini(Location target) {
        placeBlock(target.getBlock(), extra.block().createBlockData());
        Effects.play(extra.placeSound(), target);
        Location pulse = target.clone();
        repeat(1L, PULSE_PERIOD_TICKS, () -> Effects.spawn(extra.pulse(), pulse));
        if (extra.roots().enabled()) {
            later(Math.max(1, extra.roots().delayTicks()), () -> growRoots(target));
        }
        return true;
    }

    private void growRoots(Location target) {
        MoneyBeaconSettings.Roots roots = extra.roots();
        World world = target.getWorld();
        if (world == null) {
            return;
        }
        Location origin = target.clone().add(0.5, 0, 0.5);
        double offset = Randoms.between(0, FULL_CIRCLE);
        List<List<Location>> paths = new ArrayList<>();
        for (int branch = 0; branch < roots.branches(); branch++) {
            double angle = offset + FULL_CIRCLE * branch / roots.branches();
            paths.add(path(world, origin, angle, roots));
        }
        int longest = paths.stream().mapToInt(List::size).max().orElse(0);
        int[] step = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = repeat(1L, roots.periodTicks(), () -> {
            int index = step[0]++;
            if (index >= longest) {
                task[0].cancel();
                return;
            }
            for (List<Location> path : paths) {
                if (index < path.size()) {
                    BlockDisplay segment = Effects.cube(path.get(index), roots.hidden(), ROOT_SIZE, new Vector());
                    segment.setRotation((float) Math.toDegrees(Randoms.between(0, roots.yawJitter())), 0);
                    track(segment);
                    rootSegments.add(segment);
                    later(roots.periodTicks() + 1L, () -> {
                        if (segment.isValid()) {
                            segment.setBlock(roots.root().createBlockData());
                        }
                    });
                }
            }
        });
    }

    private List<Location> path(World world, Location origin, double angle, MoneyBeaconSettings.Roots roots) {
        List<Location> points = new ArrayList<>();
        double previousY = origin.getY();
        for (double distance = roots.spacing(); distance <= roots.length(); distance += roots.spacing()) {
            double x = origin.getX() + Math.cos(angle) * distance;
            double z = origin.getZ() + Math.sin(angle) * distance;
            OptionalInt ground = ground(world, (int) Math.floor(x), (int) Math.round(previousY), (int) Math.floor(z), roots);
            if (ground.isEmpty()) {
                break;
            }
            double y = ground.getAsInt() + 1;
            for (double fill = previousY; Math.abs(y - fill) > roots.verticalSpacing(); fill += Math.signum(y - fill) * roots.verticalSpacing()) {
                points.add(new Location(world, x, fill + ROOT_LIFT, z));
            }
            points.add(new Location(world, x, y + ROOT_LIFT + Randoms.between(-roots.hangJitter(), roots.hangJitter()), z));
            previousY = y;
        }
        return points;
    }

    private OptionalInt ground(World world, int x, int y, int z, MoneyBeaconSettings.Roots roots) {
        for (int dy = roots.searchUp(); dy >= -roots.searchDown(); dy--) {
            Block block = world.getBlockAt(x, y + dy - 1, z);
            if (block.getType().isSolid() && !block.getRelative(BlockFace.UP).getType().isSolid()) {
                return OptionalInt.of(block.getY());
            }
        }
        return OptionalInt.empty();
    }

    private void flashRoots() {
        MoneyBeaconSettings.Roots roots = extra.roots();
        List<BlockDisplay> alive = rootSegments.stream().filter(BlockDisplay::isValid).toList();
        if (alive.isEmpty()) {
            return;
        }
        alive.forEach(segment -> segment.setBlock(roots.flash().createBlockData()));
        later(FLASH_TICKS, () -> alive.forEach(segment -> {
            if (segment.isValid()) {
                segment.setBlock(roots.root().createBlockData());
            }
        }));
    }

    @Override
    protected void onSecond(Stage phase, int secondsLeft) {
        if (phase != Stage.ACTIVE) {
            return;
        }
        secondsActive++;
        if (secondsActive % extra.payoutInterval() != 0 || !ctx.economy().available()) {
            return;
        }
        Location center = placed().add(0.5, 0.5, 0.5);
        flashRoots();
        double base = extra.baseAmount(Bukkit.getOnlinePlayers().size());
        long now = System.currentTimeMillis();
        for (Player player : playersAround(center, extra.payoutRadius())) {
            if (player.isFlying() && extra.flightWarning()) {
                Long previous = lastWarning.get(player.getUniqueId());
                if (previous == null || now - previous >= extra.flightInterval() * MILLIS_PER_SECOND) {
                    lastWarning.put(player.getUniqueId(), now);
                    ctx.text().send(player, extra.ignore().flying() ? extra.flightBlocked() : extra.flightAllowed(), placeholders());
                }
            }
            if (skipped(player, extra.ignore())) {
                continue;
            }
            double distance = player.getLocation().distance(center);
            double factor = Math.pow(Math.max(0, 1 - distance / extra.payoutRadius()), extra.falloff());
            double amount = Math.round(Math.min(extra.payoutMax(), base * factor));
            if (amount > 0 && ctx.economy().deposit(player, amount)) {
                ctx.text().send(player, extra.payoutMessage(), with("money", ctx.economy().format(amount)));
            }
        }
    }

    @Override
    protected void onCleanup() {
        lastWarning.clear();
        rootSegments.clear();
        Location center = placed().add(0.5, 0.5, 0.5);
        Effects.play(extra.finishSound(), center);
        if (extra.finishRadius() > 0 && center.getWorld() != null) {
            center.getWorld().spawnParticle(Particle.EXPLOSION, center, (int) Math.ceil(extra.finishRadius()),
                    extra.finishRadius() / 2, extra.finishRadius() / 2, extra.finishRadius() / 2, 0);
        }
    }

    public void forgetWarnings(UUID player) {
        lastWarning.remove(player);
    }
}

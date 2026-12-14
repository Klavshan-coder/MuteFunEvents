package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.Specs;
import mutestudio.mutestudio.hook.WorldEditHook;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.EventType;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.TimeFormat;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;

public abstract class ActiveEvent {

    private static final String VANISHED_META = "vanished";
    private static final float FULL_PROGRESS = 1f;
    private static final int TICKS_PER_SECOND = 20;
    protected static final int EVENT_REGION_PRIORITY = 100;
    protected static final int ZONE_REGION_PRIORITY = 90;

    protected final EventContext ctx;
    protected final EventSettings settings;
    protected final UUID id = UUID.randomUUID();
    protected final Rarity rarity;

    private final List<BukkitTask> tasks = new ArrayList<>();
    private final List<EventChest> chests = new ArrayList<>();
    private final Set<UUID> entities = new HashSet<>();
    private final Set<UUID> barViewers = new HashSet<>();
    private Stage phase = Stage.ANNOUNCE;
    private int left;
    private int total;
    private Location target;
    private Location center;
    private Hologram hologram;
    private BossBar bossBar;
    private Cuboid protectedArea;
    private final List<String> regionIds = new ArrayList<>();
    private String regionWorld;
    private WorldEditHook.PasteResult paste;
    private boolean cleaned;
    private boolean begun;

    protected ActiveEvent(EventContext ctx, EventSettings settings, Rarity rarity) {
        this.ctx = ctx;
        this.settings = settings;
        this.rarity = rarity;
    }

    public final UUID id() {
        return id;
    }

    public final EventType type() {
        return settings.type();
    }

    public final EventSettings settings() {
        return settings;
    }

    public final Stage phase() {
        return phase;
    }

    public final int secondsLeft() {
        return left;
    }

    public final Optional<Location> center() {
        return Optional.ofNullable(center).map(Location::clone);
    }

    public final Rarity rarity() {
        return rarity;
    }

    public final boolean finished() {
        return phase == Stage.FINISHED;
    }

    public final boolean spawned() {
        return center != null;
    }

    public final boolean protects(Location location) {
        return protectedArea != null && protectedArea.contains(location);
    }

    public final CompletableFuture<Boolean> begin() {
        return resolveLocation().thenApply(resolved -> {
            if (cleaned) {
                return false;
            }
            target = resolved.orElse(null);
            begun = true;
            if (settings.times().announce() > 0) {
                enter(Stage.ANNOUNCE);
                ctx.text().broadcast(settings.broadcasts().getOrDefault(EventSettings.BROADCAST_ANNOUNCE, List.of()), placeholders());
                return true;
            }
            return spawnNow();
        }).exceptionally(error -> {
            ctx.plugin().getLogger().log(Level.SEVERE, "Ошибка запуска ивента " + type().key(), error);
            cleanup();
            return false;
        });
    }

    public final void tick() {
        if (finished() || !begun || phase == Stage.REMOVING) {
            return;
        }
        tasks.removeIf(task -> task.isCancelled() || !Bukkit.getScheduler().isQueued(task.getTaskId()) && !Bukkit.getScheduler().isCurrentlyRunning(task.getTaskId()));
        if (left > 0) {
            left--;
        }
        if (spawned()) {
            onSecond(phase, left);
            if (phase == Stage.COUNTDOWN && left > 0 && left <= settings.times().warningSeconds() && settings.times().warningSound() != null) {
                nearbyPlayers().forEach(player -> settings.times().warningSound().play(player, center));
            }
            updateVisuals();
        }
        if (left <= 0) {
            advance();
        }
    }

    public final void stop() {
        cleanup();
    }

    public final void finishEarly() {
        if (finished() || cleaned) {
            return;
        }
        if (phase != Stage.CLEANUP && settings.times().duration(Stage.CLEANUP) > 0) {
            enter(Stage.CLEANUP);
        } else {
            cleanup();
        }
    }

    public Map<String, String> placeholders() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("name", settings.name());
        values.put("chest_title", settings.chestTitle());
        values.put("seconds", String.valueOf(left));
        values.put("time", TimeFormat.pretty(left));
        values.put("rarity", rarity.name());
        values.put("stars", rarity.stars());
        Location location = center != null ? center : target;
        if (location != null) {
            values.put("x", String.valueOf(location.getBlockX()));
            values.put("y", String.valueOf(location.getBlockY()));
            values.put("z", String.valueOf(location.getBlockZ()));
            values.put("world", location.getWorld().getName());
            values.put("coords", location.getBlockX() + " " + location.getBlockY() + " " + location.getBlockZ());
        } else {
            values.put("x", "?");
            values.put("y", "?");
            values.put("z", "?");
            values.put("world", "?");
            values.put("coords", "?");
        }
        values.putAll(extraPlaceholders());
        return values;
    }

    public List<String> statusLines() {
        return settings.status().getOrDefault(phase, List.of());
    }

    protected CompletableFuture<Optional<Location>> resolveLocation() {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    protected abstract boolean spawn(Location target);

    protected void onPhase(Stage phase) {
    }

    protected void onSecond(Stage phase, int secondsLeft) {
    }

    protected void onCleanup() {
    }

    protected Map<String, String> extraPlaceholders() {
        return Map.of();
    }

    protected Location hologramBase() {
        return center;
    }

    public void onEntityDeath(EntityDeathEvent event) {
    }

    public boolean onProtectedBreak(Player player, Block block) {
        return false;
    }

    public void onEntityDamaged(Entity entity) {
    }

    protected final void setCenter(Location location) {
        this.center = location.clone();
    }

    protected final void setProtectedArea(Cuboid area) {
        this.protectedArea = area;
    }

    protected final Cuboid protectedArea() {
        return protectedArea;
    }

    protected final void createRegion(Cuboid area) {
        createRegion(area, settings.placement().regionFlags(), EVENT_REGION_PRIORITY, "");
    }

    protected final void createRegion(Cuboid area, Map<String, String> flags, int priority, String suffix) {
        if (flags.isEmpty()) {
            return;
        }
        String regionId = ctx.regions().create(type().key() + "_" + id.toString().substring(0, 8) + suffix, area, flags, priority);
        if (regionId != null) {
            regionIds.add(regionId);
            regionWorld = area.world();
        }
    }

    protected final Optional<WorldEditHook.PasteResult> pasteSchematic(Location at) {
        EventSettings.Placement placement = settings.placement();
        Optional<WorldEditHook.PasteResult> result = ctx.schematics().paste(placement.schematic(), at, placement.offset(),
                !placement.pasteAir(), placement.clearAbove() > 0, placement.clearAbove(),
                placement.terrain().clearInterior(), placement.terrain().fillBelow());
        result.ifPresent(value -> paste = value);
        return result;
    }

    protected final void placeBlock(Block block, BlockData data) {
        ctx.blocks().place(id, block, data);
    }

    protected final EventChest addChest(Location location, boolean cooling) {
        EventChest chest = new EventChest(id, location, settings.chestTitle(), rarity, cooling, settings.realItems());
        chests.add(chest);
        ctx.chests().register(chest);
        return chest;
    }

    protected final EventChest addCoolingChest(Location location, ItemStack coolingItem) {
        EventChest chest = new EventChest(id, location, settings.chestTitle(), rarity, true, settings.realItems());
        chests.add(chest);
        ctx.chests().registerCooling(chest, coolingItem);
        return chest;
    }

    protected final List<EventChest> chests() {
        return List.copyOf(chests);
    }

    protected final void track(Entity entity) {
        entities.add(entity.getUniqueId());
        ctx.entities().track(entity, this);
    }

    protected final void untrack(Entity entity) {
        entities.remove(entity.getUniqueId());
        ctx.entities().untrack(entity.getUniqueId());
    }

    protected final BukkitTask repeat(long delay, long period, Runnable action) {
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(ctx.plugin(), action, delay, period);
        tasks.add(task);
        return task;
    }

    protected final BukkitTask later(long delay, Runnable action) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(ctx.plugin(), action, delay);
        tasks.add(task);
        return task;
    }

    protected record Motion(double drag, double gravity, double maxFall, int fallStartTicks, double fallSpeed) {
    }

    protected final void simulate(Location start, Vector velocity, Motion motion, int lifetimeTicks,
                                  Consumer<Location> step, Runnable end) {
        Location position = start.clone();
        Vector speed = velocity.clone();
        int[] age = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = repeat(1L, 1L, () -> {
            age[0]++;
            speed.multiply(motion.drag());
            if (motion.fallSpeed() > 0 && age[0] >= motion.fallStartTicks()) {
                speed.setY(-motion.fallSpeed());
            } else {
                speed.setY(speed.getY() - motion.gravity());
            }
            if (motion.maxFall() > 0 && speed.getY() < -motion.maxFall()) {
                speed.setY(-motion.maxFall());
            }
            position.add(speed);
            step.accept(position.clone());
            if (age[0] >= lifetimeTicks) {
                task[0].cancel();
                end.run();
            }
        });
    }

    protected final Collection<Player> nearbyPlayers() {
        return center == null ? List.of() : playersAround(center, settings.radius());
    }

    protected static Collection<Player> playersAround(Location location, double radius) {
        if (location.getWorld() == null) {
            return List.of();
        }
        double squared = radius * radius;
        List<Player> result = new ArrayList<>();
        for (Player player : location.getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(location) <= squared) {
                result.add(player);
            }
        }
        return result;
    }

    protected static boolean skipped(Player player, Specs.SkipRules rules) {
        if (rules.nonSurvival() && player.getGameMode() != GameMode.SURVIVAL) {
            return true;
        }
        if (rules.flying() && player.isFlying()) {
            return true;
        }
        if (rules.allowFlight() && player.getAllowFlight()) {
            return true;
        }
        if (rules.invulnerable() && player.isInvulnerable()) {
            return true;
        }
        if (rules.vanished()) {
            for (MetadataValue value : player.getMetadata(VANISHED_META)) {
                if (value.asBoolean()) {
                    return true;
                }
            }
        }
        return false;
    }

    protected final void launchItem(Location from, ItemStack stack, Vector velocity, Specs.ItemTrail trail) {
        if (from.getWorld() == null) {
            return;
        }
        Item item = from.getWorld().dropItem(from, stack, dropped -> {
            dropped.setVelocity(velocity);
            dropped.setPickupDelay(TICKS_PER_SECOND);
        });
        if (trail == null || !trail.enabled() || trail.particle() == null) {
            return;
        }
        if (trail.fire()) {
            item.setVisualFire(TriState.TRUE);
        }
        int maxRuns = trail.maxSeconds() * TICKS_PER_SECOND / trail.periodTicks();
        int[] runs = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(ctx.plugin(), () -> {
            runs[0]++;
            if (!item.isValid() || runs[0] > maxRuns || trail.stopOnGround() && item.isOnGround()) {
                if (item.isValid() && trail.fire()) {
                    item.setVisualFire(TriState.NOT_SET);
                }
                holder[0].cancel();
                return;
            }
            Location at = item.getLocation();
            if (trail.backOffset() != 0 && item.getVelocity().lengthSquared() > 0) {
                at.subtract(item.getVelocity().normalize().multiply(trail.backOffset()));
            }
            trail.particle().spawn(at);
        }, trail.periodTicks(), trail.periodTicks());
        tasks.add(holder[0]);
    }

    private boolean spawnNow() {
        if (target == null && requiresTarget()) {
            ctx.plugin().getLogger().warning("Не найдено место для ивента " + type().key());
            cleanup();
            return false;
        }
        boolean spawnedOk;
        try {
            spawnedOk = spawn(target);
        } catch (RuntimeException exception) {
            ctx.plugin().getLogger().log(Level.SEVERE, "Ошибка спавна ивента " + type().key(), exception);
            spawnedOk = false;
        }
        if (!spawnedOk || center == null) {
            cleanup();
            return false;
        }
        if (settings.spawnSound() != null) {
            Bukkit.getOnlinePlayers().forEach(settings.spawnSound()::play);
        }
        ctx.text().broadcast(settings.broadcasts().getOrDefault(EventSettings.BROADCAST_SPAWN, List.of()), placeholders());
        if (settings.hologram().enabled()) {
            Location base = hologramBase();
            if (base != null) {
                double bottom = settings.hologram().bottom();
                hologram = new Hologram(base.clone().add(settings.hologram().offset()), settings.hologram().spacing(),
                        Double.isNaN(bottom) ? bottom : base.getY() + bottom, this::track);
            }
        }
        enter(settings.times().countdown() > 0 ? Stage.COUNTDOWN : Stage.ACTIVE);
        return true;
    }

    protected boolean unlockOnActive() {
        return true;
    }

    protected final void unlockChests() {
        chests.forEach(EventChest::unlock);
    }

    protected boolean requiresTarget() {
        return true;
    }

    private void advance() {
        switch (phase) {
            case ANNOUNCE -> spawnNow();
            case COUNTDOWN -> enter(Stage.ACTIVE);
            case ACTIVE -> {
                if (settings.times().duration(Stage.CLEANUP) > 0) {
                    enter(Stage.CLEANUP);
                } else {
                    cleanup();
                }
            }
            case CLEANUP -> cleanup();
            case FINISHED -> {
            }
        }
    }

    private void enter(Stage next) {
        phase = next;
        total = settings.times().duration(next);
        left = total;
        if (next == Stage.ACTIVE && unlockOnActive()) {
            chests.forEach(EventChest::unlock);
        }
        if (next == Stage.CLEANUP) {
            chests.forEach(EventChest::lock);
            if (settings.closeChests()) {
                chests.forEach(ctx.chests()::closeViewers);
            }
        }
        if (next != Stage.ANNOUNCE) {
            onPhase(next);
            if (!finished()) {
                updateVisuals();
            }
        }
    }

    private void updateVisuals() {
        if (center == null || finished()) {
            return;
        }
        Map<String, String> values = placeholders();
        if (hologram != null) {
            List<String> lines = settings.hologram().lines().getOrDefault(phase, List.of());
            List<Component> content = new ArrayList<>(lines.size());
            for (String line : lines) {
                content.add(ctx.text().component(line, values));
            }
            hologram.update(content);
        }
        updateBossBar(values);
    }

    private void updateBossBar(Map<String, String> values) {
        EventSettings.Bossbar bar = settings.bossbar();
        String title = bar.titles().get(phase);
        if (!bar.enabled() || title == null) {
            hideBossBar();
            return;
        }
        float progress = total <= 0 ? FULL_PROGRESS : Math.max(0f, Math.min(FULL_PROGRESS, (float) left / total));
        Component name = ctx.text().component(title, values);
        if (bossBar == null) {
            bossBar = BossBar.bossBar(name, progress, bar.color(), bar.overlay());
        } else {
            bossBar.name(name);
            bossBar.progress(progress);
        }
        Set<UUID> inside = new HashSet<>();
        for (Player player : nearbyPlayers()) {
            inside.add(player.getUniqueId());
            if (barViewers.add(player.getUniqueId())) {
                player.showBossBar(bossBar);
            }
        }
        for (UUID viewer : new ArrayList<>(barViewers)) {
            if (!inside.contains(viewer)) {
                barViewers.remove(viewer);
                Player player = Bukkit.getPlayer(viewer);
                if (player != null) {
                    player.hideBossBar(bossBar);
                }
            }
        }
    }

    public final void forgetPlayer(UUID player) {
        barViewers.remove(player);
    }

    private void hideBossBar() {
        if (bossBar == null) {
            return;
        }
        for (UUID viewer : barViewers) {
            Player player = Bukkit.getPlayer(viewer);
            if (player != null) {
                player.hideBossBar(bossBar);
            }
        }
        barViewers.clear();
    }

    private void cleanup() {
        if (cleaned) {
            return;
        }
        cleaned = true;
        phase = Stage.FINISHED;
        left = 0;
        try {
            onCleanup();
        } catch (RuntimeException exception) {
            ctx.plugin().getLogger().log(Level.SEVERE, "Ошибка завершения ивента " + type().key(), exception);
        }
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        chests.forEach(ctx.chests()::unregister);
        chests.clear();
        for (UUID entityId : entities) {
            ctx.entities().untrack(entityId);
            Entity entity = Bukkit.getEntity(entityId);
            if (entity != null) {
                entity.remove();
            }
        }
        entities.clear();
        if (hologram != null) {
            hologram.remove();
            hologram = null;
        }
        hideBossBar();
        for (String regionId : regionIds) {
            ctx.regions().remove(regionWorld, regionId);
        }
        regionIds.clear();
        ctx.blocks().restore(id);
        if (paste != null) {
            WorldEditHook.PasteResult result = paste;
            paste = null;
            phase = Stage.REMOVING;
            ctx.schematics().restoreGradually(result.id(), result.bounds(), ctx.configs().get().settings().restoreEffects(),
                    () -> phase = Stage.FINISHED);
        }
    }

    protected final Map<String, String> with(Object... pairs) {
        return Placeholders.merge(placeholders(), Placeholders.of(pairs));
    }
}

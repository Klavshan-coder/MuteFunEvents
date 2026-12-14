package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.MassacreSettings;
import mutestudio.mutestudio.model.BlockPos;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.Randoms;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class MassacreEvent extends ActiveEvent {

    private final MassacreSettings extra;
    private final Map<UUID, MassacreSettings.Tier> mobs = new HashMap<>();
    private int kills;
    private int secondsActive;
    private boolean evacuated;

    public MassacreEvent(EventContext ctx, EventSettings settings, MassacreSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    public MassacreSettings extra() {
        return extra;
    }

    public boolean portalOpen() {
        return phase() == Stage.ACTIVE;
    }

    @Override
    protected CompletableFuture<Optional<Location>> resolveLocation() {
        World world = Bukkit.getWorld(extra.arenaWorld());
        return CompletableFuture.completedFuture(world == null ? Optional.empty()
                : Optional.of(new Location(world, extra.arenaPoint().getX(), extra.arenaPoint().getY(), extra.arenaPoint().getZ())));
    }

    @Override
    protected boolean spawn(Location target) {
        setCenter(target);
        return true;
    }

    public Optional<Location> arena() {
        return center();
    }

    public Optional<Location> exitPoint() {
        World world = Bukkit.getWorld(extra.exitWorld());
        return world == null ? Optional.empty()
                : Optional.of(new Location(world, extra.exitPoint().getX(), extra.exitPoint().getY(), extra.exitPoint().getZ()));
    }

    @Override
    protected Map<String, String> extraPlaceholders() {
        return Placeholders.of("kills", kills, "goal", extra.goalKills(), "alive", mobs.size(),
                "mobs", Math.max(0, extra.goalKills() - kills));
    }

    @Override
    protected void onSecond(Stage phase, int secondsLeft) {
        if (phase != Stage.ACTIVE) {
            return;
        }
        secondsActive++;
        if (secondsActive % extra.waveInterval() == 1 || extra.waveInterval() == 1) {
            spawnWave();
        }
    }

    private void spawnWave() {
        int amount = Math.min(Randoms.between(extra.waveMin(), extra.waveMax()), extra.maxAlive() - mobs.size());
        for (int index = 0; index < amount && !extra.mobs().isEmpty(); index++) {
            MassacreSettings.MobSpec spec = Randoms.pick(extra.mobs());
            List<BlockPos> points = extra.spawnPoints().getOrDefault(spec.tier(), List.of());
            if (points.isEmpty()) {
                continue;
            }
            BlockPos point = Randoms.pick(points);
            World world = Bukkit.getWorld(point.world());
            if (world == null) {
                continue;
            }
            Location location = new Location(world, point.x() + 0.5, point.y(), point.z() + 0.5);
            Entity spawned = world.spawnEntity(location, spec.type());
            if (!(spawned instanceof LivingEntity living)) {
                spawned.remove();
                continue;
            }
            configure(living, spec);
            track(living);
            mobs.put(living.getUniqueId(), spec.tier());
        }
    }

    private void configure(LivingEntity living, MassacreSettings.MobSpec spec) {
        double health = Randoms.between(spec.minHealth(), spec.maxHealth());
        AttributeInstance max = living.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) {
            max.setBaseValue(health);
            living.setHealth(health);
        }
        living.setRemoveWhenFarAway(false);
        if (living instanceof Mob mob) {
            mob.setPersistent(false);
        }
        EntityEquipment equipment = living.getEquipment();
        if (equipment != null && !spec.weapon().isAir()) {
            equipment.setItemInMainHand(new ItemStack(spec.weapon()));
            equipment.setItemInMainHandDropChance(0f);
        }
        living.setCustomNameVisible(true);
        updateName(living);
    }

    private void updateName(LivingEntity living) {
        AttributeInstance attribute = living.getAttribute(Attribute.MAX_HEALTH);
        int health = (int) Math.ceil(living.getHealth());
        int max = (int) Math.ceil(attribute == null ? living.getHealth() : attribute.getValue());
        living.customName(ctx.text().component(extra.mobName(), Placeholders.of(
                "health", health, "max_health", max)));
    }

    @Override
    public void onEntityDamaged(Entity entity) {
        if (entity instanceof LivingEntity living) {
            later(1L, () -> {
                if (living.isValid()) {
                    updateName(living);
                }
            });
        }
    }

    @Override
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        MassacreSettings.Tier difficulty = mobs.remove(entity.getUniqueId());
        untrack(entity);
        event.getDrops().clear();
        event.setDroppedExp(0);
        if (difficulty == null) {
            return;
        }
        kills++;
        double chance = difficulty == MassacreSettings.Tier.HARD ? extra.hardSoulChance() : extra.soulChance();
        if (entity.getKiller() != null && Randoms.chance(chance)) {
            event.getDrops().add(ctx.items().soulItem(extra.soulItem(), 1));
        }
        if (kills >= extra.goalKills()) {
            finishEarly();
        }
    }

    @Override
    protected void onPhase(Stage phase) {
        if (phase == Stage.CLEANUP) {
            evacuate();
        }
    }

    @Override
    protected void onCleanup() {
        evacuate();
        mobs.clear();
    }

    private void evacuate() {
        if (evacuated) {
            return;
        }
        evacuated = true;
        World eventWorld = Bukkit.getWorld(extra.arenaWorld());
        Optional<Location> exit = exitPoint();
        if (eventWorld == null || exit.isEmpty()) {
            return;
        }
        Title title = Title.title(ctx.text().component(extra.finishTitle(), placeholders()), ctx.text().component(extra.finishSubtitle(), placeholders()));
        for (Player player : List.copyOf(eventWorld.getPlayers())) {
            player.teleportAsync(exit.get());
            player.showTitle(title);
        }
    }
}

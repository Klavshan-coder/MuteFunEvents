package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.AltarSettings;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.Randoms;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AltarEvent extends PlacedEvent {

    private static final int TICKS_PER_SECOND = 20;
    private static final int MOB_SPREAD = 4;
    private static final double DEBRIS_SCALE = 0.5;
    private static final int PLACE_PERIOD_TICKS = 5;

    private final AltarSettings extra;
    private final Set<UUID> alive = new HashSet<>();
    private int spawnedCount;
    private boolean pasted;
    private boolean stopShown;
    private int emptySeconds;

    public AltarEvent(EventContext ctx, EventSettings settings, AltarSettings extra, Rarity rarity, Location placed, UUID placer) {
        super(ctx, settings, rarity, placed, placer);
        this.extra = extra;
    }

    @Override
    protected boolean spawnMini(Location target) {
        if (!settings.placement().schematic().isBlank() && ctx.schematics().available()) {
            var result = pasteSchematic(target);
            pasted = result.isPresent();
            result.ifPresent(paste -> setProtectedArea(paste.bounds().expand(1, 1)));
        }
        if (!pasted) {
            placeBlock(target.getBlock(), extra.fallbackBlock().createBlockData());
        }
        Effects.play(extra.placeSound(), target);
        Location base = target.clone().add(0.5, 1, 0.5);
        int runs = extra.placeSeconds() * TICKS_PER_SECOND / PLACE_PERIOD_TICKS;
        for (int index = 0; index < runs; index++) {
            later((long) index * PLACE_PERIOD_TICKS + 1, () -> Effects.spawn(extra.spawnParticle(), base));
        }
        return true;
    }

    @Override
    protected void onPhase(Stage phase) {
        if (phase != Stage.ACTIVE) {
            if (phase == Stage.CLEANUP) {
                stopEffects();
            }
            return;
        }
        long interval = Math.max(1L, (long) extra.spawnSeconds() * TICKS_PER_SECOND / extra.mobCount());
        repeat(1L, interval, () -> {
            if (spawnedCount >= extra.mobCount() || extra.mobs().isEmpty()) {
                return;
            }
            spawnMob();
        });
    }

    @Override
    protected Map<String, String> extraPlaceholders() {
        return Placeholders.of("alive", alive.size(), "total", extra.mobCount());
    }

    @Override
    protected void onSecond(Stage phase, int secondsLeft) {
        if (phase != Stage.ACTIVE) {
            return;
        }
        for (UUID id : alive) {
            if (Bukkit.getEntity(id) instanceof Mob mob && Randoms.chance(extra.ambientChance())) {
                Sound sound = mob.getAmbientSound();
                if (sound != null) {
                    mob.getWorld().playSound(mob, sound, 1f, 1f);
                }
            }
        }
        if (!alive.isEmpty()) {
            emptySeconds = 0;
            return;
        }
        emptySeconds++;
        if (spawnedCount >= extra.mobCount() || emptySeconds >= extra.noMobsTimeout()) {
            finishEarly();
        }
    }

    private void spawnMob() {
        Location base = placed().add(0.5, 1, 0.5);
        Location location = base.clone().add(Randoms.between(-MOB_SPREAD, MOB_SPREAD), 0, Randoms.between(-MOB_SPREAD, MOB_SPREAD));
        location.setY(location.getWorld().getHighestBlockYAt(location) + 1);
        AltarSettings.MobSpec spec = Randoms.pick(extra.mobs());
        Entity spawned = location.getWorld().spawnEntity(base, spec.type());
        spawnedCount++;
        if (!(spawned instanceof LivingEntity living)) {
            spawned.remove();
            return;
        }
        AttributeInstance health = living.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(spec.health());
            living.setHealth(spec.health());
        }
        AttributeInstance damage = living.getAttribute(Attribute.ATTACK_DAMAGE);
        if (damage != null) {
            damage.setBaseValue(spec.damage());
        }
        living.setRemoveWhenFarAway(false);
        living.setCustomNameVisible(true);
        updateName(living, spec);
        track(living);
        alive.add(living.getUniqueId());
        Effects.spawn(extra.spawnParticle(), base);
        fly(living, base, location);
    }

    private void fly(LivingEntity living, Location from, Location to) {
        if (living instanceof Mob mob) {
            mob.setAware(false);
        }
        living.setGravity(false);
        Location top = from.clone().add(0, extra.flyHeight(), 0);
        int total = extra.flyUpTicks() + extra.flySideTicks();
        int[] age = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = repeat(1L, 1L, () -> {
            age[0]++;
            if (!living.isValid()) {
                task[0].cancel();
                return;
            }
            Location next;
            if (age[0] <= extra.flyUpTicks()) {
                next = from.clone().add(0, extra.flyHeight() * age[0] / extra.flyUpTicks(), 0);
            } else {
                double progress = (double) (age[0] - extra.flyUpTicks()) / extra.flySideTicks();
                next = top.clone().add(to.clone().subtract(top).toVector().multiply(progress));
            }
            next.setYaw(living.getLocation().getYaw());
            living.teleport(next);
            Effects.spawn(extra.flyParticle(), next);
            if (age[0] >= total) {
                task[0].cancel();
                living.setGravity(true);
                if (living instanceof Mob mob) {
                    mob.setAware(true);
                }
                Effects.spawn(extra.landParticle(), to);
            }
        });
    }

    private void updateName(LivingEntity living, AltarSettings.MobSpec spec) {
        if (spec.name().isEmpty()) {
            return;
        }
        AttributeInstance max = living.getAttribute(Attribute.MAX_HEALTH);
        int health = (int) Math.ceil(living.getHealth());
        int maxHealth = (int) Math.ceil(max == null ? spec.health() : max.getValue());
        living.customName(ctx.text().component(spec.name(), Placeholders.of(
                "health", health, "max_health", maxHealth)));
    }

    @Override
    public void onEntityDamaged(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        later(1L, () -> {
            if (!living.isValid()) {
                return;
            }
            extra.mobs().stream().filter(spec -> spec.type() == living.getType()).findFirst()
                    .ifPresent(spec -> updateName(living, spec));
        });
    }

    @Override
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        alive.remove(entity.getUniqueId());
        untrack(entity);
        event.getDrops().clear();
        event.setDroppedExp(0);
        Player killer = entity.getKiller();
        if (killer == null) {
            return;
        }
        if (ctx.economy().available() && extra.moneyMax() > 0) {
            double amount = Math.round(Randoms.between(extra.moneyMin(), extra.moneyMax()));
            if (ctx.economy().deposit(killer, amount)) {
                ctx.text().send(killer, extra.moneyMessage(), with("money", ctx.economy().format(amount)));
            }
        }
        if (Randoms.chance(extra.dropChance())) {
            ctx.loot().single(rarity.id()).ifPresent(event.getDrops()::add);
        }
    }

    @Override
    protected void onCleanup() {
        stopEffects();
        alive.clear();
    }

    private void stopEffects() {
        if (stopShown) {
            return;
        }
        stopShown = true;
        Location center = placed().add(0.5, 1, 0.5);
        Effects.play(extra.finishSound(), center);
        int runs = Math.max(1, extra.stopSeconds());
        for (int index = 0; index < runs; index++) {
            later((long) index * TICKS_PER_SECOND + 1, () -> Effects.spawn(extra.finishParticle(), center));
        }
        Effects.spawn(extra.finishParticle(), center);
        if (!extra.debrisEnabled() || center.getWorld() == null) {
            return;
        }
        for (int index = 0; index < extra.debrisCount(); index++) {
            Vector velocity = Effects.randomHorizontal(Randoms.between(0, extra.debrisSpread()))
                    .setY(Randoms.between(extra.debrisUpMin(), extra.debrisUpMax())).multiply(extra.debrisPower() * DEBRIS_SCALE);
            center.getWorld().spawnParticle(Particle.BLOCK, center, 0, velocity.getX(), velocity.getY(), velocity.getZ(), 1,
                    extra.debrisBlock().createBlockData(), true);
        }
    }
}

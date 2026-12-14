package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.GraveyardSettings;
import mutestudio.mutestudio.config.event.Specs;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Placeholders;
import mutestudio.mutestudio.util.Randoms;
import net.kyori.adventure.title.Title;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class GraveyardEvent extends StructureEvent {

    private static final int TICKS_PER_SECOND = 20;

    private final GraveyardSettings extra;
    private final Set<UUID> alive = new HashSet<>();
    private final List<Block> graves = new ArrayList<>();
    private final List<Block> doors = new ArrayList<>();
    private final Map<Block, BlockData> flowers = new LinkedHashMap<>();
    private final Set<Block> picked = new HashSet<>();
    private BukkitTask spawner;
    private boolean doorsOpened;

    public GraveyardEvent(EventContext ctx, EventSettings settings, GraveyardSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    @Override
    protected Set<Material> markerMaterials() {
        return extra.graveBlocks();
    }

    @Override
    protected boolean afterPaste(Cuboid area) {
        for (Material grave : extra.graveBlocks()) {
            graves.addAll(markers(grave));
        }
        World world = org.bukkit.Bukkit.getWorld(area.world());
        if (world == null) {
            return true;
        }
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int y = area.minY(); y <= area.maxY(); y++) {
                for (int z = area.minZ(); z <= area.maxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    BlockData data = block.getBlockData();
                    if (data instanceof Openable openable && !openable.isOpen() && !settings.placement().chestBlocks().contains(block.getType())) {
                        doors.add(block);
                    } else if (Tag.SMALL_FLOWERS.isTagged(block.getType())) {
                        flowers.put(block, data);
                    }
                }
            }
        }
        repeat(extra.pulseTicks(), extra.pulseTicks(), this::pulse);
        return true;
    }

    @Override
    protected void onPhase(Stage phase) {
        if (phase == Stage.ACTIVE) {
            openDoors();
            if (spawner == null) {
                spawner = repeat(1L, extra.intervalTicks(), this::spawnMob);
            }
        }
        if (phase == Stage.CLEANUP && spawner != null) {
            spawner.cancel();
        }
    }

    private void openDoors() {
        if (doorsOpened) {
            return;
        }
        doorsOpened = true;
        for (int index = 0; index < doors.size(); index++) {
            Block door = doors.get(index);
            later((long) index * extra.doorStepTicks() + 1, () -> {
                if (door.getBlockData() instanceof Openable openable) {
                    openable.setOpen(true);
                    door.setBlockData(openable, false);
                    Effects.play(extra.doorSound(), door.getLocation().add(0.5, 0.5, 0.5));
                }
            });
        }
    }

    private void pulse() {
        List<Block> regrow = new ArrayList<>();
        for (Block block : picked) {
            if (Randoms.chance(extra.regrowChance())) {
                regrow.add(block);
            }
        }
        picked.removeAll(regrow);
        for (int index = 0; index < regrow.size(); index += extra.growPerStep()) {
            List<Block> batch = regrow.subList(index, Math.min(regrow.size(), index + extra.growPerStep()));
            List<Block> copy = List.copyOf(batch);
            later((long) (index / extra.growPerStep()) * extra.growStepTicks() + 1, () -> copy.forEach(block -> {
                if (block.getType().isAir()) {
                    block.setBlockData(flowers.get(block), false);
                }
            }));
        }
    }

    @Override
    public boolean onProtectedBreak(Player player, Block block) {
        if (!flowers.containsKey(block) || picked.contains(block) || phase() != Stage.ACTIVE) {
            return false;
        }
        picked.add(block);
        block.setType(Material.AIR, false);
        Location at = block.getLocation().add(0.5, 0.3, 0.5);
        if (!extra.curses().isEmpty() && Randoms.chance(extra.curseChance())) {
            curse(player);
            return true;
        }
        for (GraveyardSettings.Drop drop : extra.flowerDrops()) {
            if (Randoms.chance(drop.chance())) {
                drop(at, drop).forEach(item -> at.getWorld().dropItemNaturally(at, item));
            }
        }
        return true;
    }

    private void curse(Player player) {
        Specs.EffectSpec curse = Randoms.pick(extra.curses());
        player.addPotionEffect(new PotionEffect(curse.type(), curse.seconds() * TICKS_PER_SECOND, curse.amplifier()));
        player.showTitle(Title.title(ctx.text().component(extra.curseTitle(), placeholders()),
                ctx.text().component(extra.curseSubtitle(), placeholders())));
        if (extra.curseSound() != null) {
            extra.curseSound().play(player);
        }
    }

    private List<ItemStack> drop(Location at, GraveyardSettings.Drop drop) {
        if (drop.loot()) {
            return ctx.loot().single(rarity.id()).map(List::of).orElse(List.of());
        }
        return List.of(new ItemStack(drop.material(), Randoms.between(drop.min(), drop.max())));
    }

    private void spawnMob() {
        if (alive.size() >= extra.maxAlive()) {
            return;
        }
        Location center = center().orElse(null);
        if (center == null || center.getWorld() == null) {
            return;
        }
        World world = center.getWorld();
        Location location;
        if (!graves.isEmpty()) {
            Block grave = Randoms.pick(graves);
            location = grave.getLocation().add(0.5, 1, 0.5);
            Effects.play(extra.graveSound(), location);
            world.spawnParticle(org.bukkit.Particle.BLOCK, location, 20, 0.3, 0.2, 0.3, 0, grave.getBlockData());
        } else {
            int x = center.getBlockX() + Randoms.between(-extra.spawnRadius(), extra.spawnRadius());
            int z = center.getBlockZ() + Randoms.between(-extra.spawnRadius(), extra.spawnRadius());
            location = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES).getLocation().add(0.5, 1, 0.5);
        }
        Entity spawned = world.spawnEntity(location, Randoms.pick(extra.types()));
        if (!(spawned instanceof LivingEntity living)) {
            spawned.remove();
            return;
        }
        boolean elite = Randoms.chance(extra.eliteChance());
        double health = elite ? extra.health() * extra.eliteMultiplier() : extra.health();
        AttributeInstance max = living.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) {
            max.setBaseValue(health);
            living.setHealth(health);
        }
        String name = elite ? extra.eliteName() : extra.name();
        if (!name.isEmpty()) {
            living.customName(ctx.text().component(name, Placeholders.of("health", (int) health)));
            living.setCustomNameVisible(true);
        }
        living.setRemoveWhenFarAway(false);
        track(living);
        alive.add(living.getUniqueId());
        Effects.play(extra.spawnSound(), location);
    }

    @Override
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        alive.remove(entity.getUniqueId());
        untrack(entity);
        event.getDrops().clear();
        event.setDroppedExp(0);
        if (entity.getKiller() == null) {
            return;
        }
        for (GraveyardSettings.Drop drop : extra.drops()) {
            if (Randoms.chance(drop.chance())) {
                event.getDrops().addAll(drop(entity.getLocation(), drop));
            }
        }
    }

    @Override
    protected void onCleanup() {
        alive.clear();
        picked.clear();
    }
}

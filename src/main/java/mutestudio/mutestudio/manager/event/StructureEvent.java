package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.hook.WorldEditHook;
import mutestudio.mutestudio.model.Cuboid;
import mutestudio.mutestudio.model.Rarity;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public abstract class StructureEvent extends ActiveEvent {

    private static final int PROTECTION_PADDING = 1;

    private final Map<Material, List<Block>> markers = new EnumMap<>(Material.class);
    private Cuboid bounds;

    protected StructureEvent(EventContext ctx, EventSettings settings, Rarity rarity) {
        super(ctx, settings, rarity);
    }

    @Override
    protected CompletableFuture<Optional<Location>> resolveLocation() {
        return ctx.locations().take(settings.placement());
    }

    @Override
    protected final boolean spawn(Location target) {
        Optional<WorldEditHook.PasteResult> result = pasteSchematic(target);
        if (result.isEmpty()) {
            return false;
        }
        bounds = result.get().bounds();
        scan(bounds, markerMaterials());
        for (Material chestMaterial : settings.placement().chestBlocks()) {
            for (Block block : markers(chestMaterial)) {
                addChest(block.getLocation(), false);
            }
        }
        setCenter(result.get().origin());
        setProtectedArea(bounds.expand(PROTECTION_PADDING, PROTECTION_PADDING));
        createRegion(bounds);
        ctx.locations().markUsed(result.get().origin());
        return afterPaste(bounds);
    }

    protected abstract Set<Material> markerMaterials();

    protected boolean afterPaste(Cuboid area) {
        return true;
    }

    protected final List<Block> markers(Material material) {
        return markers.getOrDefault(material, List.of());
    }

    protected final Cuboid bounds() {
        return bounds;
    }

    private void scan(Cuboid area, Set<Material> extra) {
        World world = org.bukkit.Bukkit.getWorld(area.world());
        if (world == null) {
            return;
        }
        Set<Material> chestBlocks = settings.placement().chestBlocks();
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int y = area.minY(); y <= area.maxY(); y++) {
                for (int z = area.minZ(); z <= area.maxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    Material type = block.getType();
                    if (chestBlocks.contains(type) || extra.contains(type)) {
                        markers.computeIfAbsent(type, key -> new ArrayList<>()).add(block);
                    }
                }
            }
        }
    }
}

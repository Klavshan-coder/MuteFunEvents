package mutestudio.mutestudio.manager.event;

import mutestudio.mutestudio.config.EventSettings;
import mutestudio.mutestudio.config.event.BeaconSettings;
import mutestudio.mutestudio.config.event.Specs;
import mutestudio.mutestudio.model.Rarity;
import mutestudio.mutestudio.model.Stage;
import mutestudio.mutestudio.util.Placeholders;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class BeaconEvent extends StructureEvent {

    private static final int TICKS_PER_SECOND = 20;

    private final BeaconSettings extra;
    private final Map<UUID, Double> earned = new HashMap<>();
    private int secondsActive;
    private boolean topShown;
    private boolean exploded;

    public BeaconEvent(EventContext ctx, EventSettings settings, BeaconSettings extra, Rarity rarity) {
        super(ctx, settings, rarity);
        this.extra = extra;
    }

    @Override
    protected Set<Material> markerMaterials() {
        return Set.of(extra.coreBlock());
    }

    @Override
    protected void onPhase(Stage phase) {
        if (phase == Stage.ACTIVE) {
            repeat(1L, extra.auraIntervalTicks(), this::dust);
        }
        if (phase == Stage.CLEANUP) {
            showTop();
            explode();
        }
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
        center().ifPresent(center -> {
            for (Player player : playersAround(center, extra.payoutRadius())) {
                if (skipped(player, extra.ignore()) || !ctx.economy().deposit(player, extra.payoutAmount())) {
                    continue;
                }
                earned.merge(player.getUniqueId(), extra.payoutAmount(), Double::sum);
                ctx.text().send(player, extra.payoutMessage(), with("money", ctx.economy().format(extra.payoutAmount())));
            }
        });
    }

    @Override
    protected void onCleanup() {
        showTop();
        explode();
        earned.clear();
    }

    private void explode() {
        if (exploded) {
            return;
        }
        exploded = true;
        List<Location> sources = new ArrayList<>();
        for (Block block : markers(extra.coreBlock())) {
            sources.add(block.getLocation().add(0.5, 0.5, 0.5));
        }
        if (sources.isEmpty()) {
            center().ifPresent(center -> sources.add(center.clone().add(0.5, 0.5, 0.5)));
        }
        sources.forEach(source -> Effects.all(source, extra.finale()));
    }

    private void dust() {
        List<Location> sources = new ArrayList<>();
        for (Block block : markers(extra.coreBlock())) {
            sources.add(block.getLocation().add(0.5, 0.5, 0.5));
        }
        if (sources.isEmpty()) {
            center().ifPresent(center -> sources.add(center.clone().add(0.5, 0.5, 0.5)));
        }
        for (Location source : sources) {
            Effects.ring(source.clone().add(0, extra.ringHeight(), 0), extra.ringParticle(), extra.ringRadius(), extra.ringPoints());
            if (extra.auraSound() != null) {
                extra.auraSound().play(source.clone().add(0, extra.auraSoundHeight(), 0));
            }
            for (Player player : playersAround(source, extra.auraRadius())) {
                for (Specs.EffectSpec effect : extra.auraEffects()) {
                    player.addPotionEffect(new PotionEffect(effect.type(), effect.seconds() * TICKS_PER_SECOND, effect.amplifier(), true, false));
                }
            }
        }
    }

    private void showTop() {
        if (topShown || !extra.leaderboardEnabled() || earned.isEmpty()) {
            return;
        }
        topShown = true;
        List<Map.Entry<UUID, Double>> sorted = new ArrayList<>(earned.entrySet());
        sorted.sort(Map.Entry.<UUID, Double>comparingByValue().reversed());
        List<String> lines = new ArrayList<>();
        lines.add(extra.leaderboardHeader());
        int place = 1;
        for (Map.Entry<UUID, Double> entry : sorted.subList(0, Math.min(extra.leaderboardSize(), sorted.size()))) {
            OfflinePlayer player = Bukkit.getOfflinePlayer(entry.getKey());
            lines.add(Placeholders.apply(extra.leaderboardLine(), Placeholders.of(
                    "place", place++,
                    "player", player.getName() == null ? "?" : player.getName(),
                    "money", ctx.economy().format(entry.getValue()))));
        }
        ctx.text().broadcast(lines, placeholders());
    }
}

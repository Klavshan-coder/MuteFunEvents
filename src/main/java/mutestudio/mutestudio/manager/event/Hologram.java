package mutestudio.mutestudio.manager.event;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class Hologram {

    private final Location base;
    private final double lineHeight;
    private final double bottom;
    private final Consumer<TextDisplay> registrar;
    private final List<TextDisplay> lines = new ArrayList<>();

    Hologram(Location base, double lineHeight, double bottom, Consumer<TextDisplay> registrar) {
        this.base = base.clone();
        this.lineHeight = lineHeight;
        this.bottom = bottom;
        this.registrar = registrar;
    }

    void update(List<Component> content) {
        if (base.getWorld() == null) {
            return;
        }
        while (lines.size() > content.size()) {
            lines.remove(lines.size() - 1).remove();
        }
        for (int index = 0; index < content.size(); index++) {
            Component line = content.get(index);
            if (index < lines.size()) {
                TextDisplay display = lines.get(index);
                if (!line.equals(display.text())) {
                    display.text(line);
                }
                continue;
            }
            Location at = position(index, content.size());
            TextDisplay display = base.getWorld().spawn(at, TextDisplay.class, spawned -> {
                spawned.text(line);
                spawned.setBillboard(Display.Billboard.CENTER);
                spawned.setPersistent(false);
                spawned.setShadowed(true);
                spawned.setDefaultBackground(false);
            });
            registrar.accept(display);
            lines.add(display);
        }
        relayout();
    }

    void remove() {
        lines.forEach(TextDisplay::remove);
        lines.clear();
    }

    private void relayout() {
        for (int index = 0; index < lines.size(); index++) {
            Location target = position(index, lines.size());
            TextDisplay display = lines.get(index);
            if (display.getLocation().distanceSquared(target) > 1.0E-4) {
                display.teleport(target);
            }
        }
    }

    private Location position(int index, int count) {
        if (Double.isNaN(bottom)) {
            return base.clone().add(0, (count - 1 - index) * lineHeight, 0);
        }
        double lowest = Math.max(base.getY() - (count - 1) * lineHeight, bottom);
        Location at = base.clone();
        at.setY(lowest + (count - 1 - index) * lineHeight);
        return at;
    }
}

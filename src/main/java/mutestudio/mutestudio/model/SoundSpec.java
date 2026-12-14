package mutestudio.mutestudio.model;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

public record SoundSpec(Sound sound, float volume, float pitch) {

    public void play(Location location) {
        if (location.getWorld() != null) {
            location.getWorld().playSound(location, sound, SoundCategory.MASTER, volume, pitch);
        }
    }

    public void play(Player player) {
        player.playSound(player.getLocation(), sound, SoundCategory.MASTER, volume, pitch);
    }

    public void play(Player player, Location location) {
        player.playSound(location, sound, SoundCategory.MASTER, volume, pitch);
    }
}

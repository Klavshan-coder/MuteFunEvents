package mutestudio.mutestudio.model;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

public record ParticleSpec(Particle particle, int amount, double offsetX, double offsetY, double offsetZ,
                           double speed, Vector shift, Vector scatter, Object data) {

    public void spawn(Location location) {
        spawn(location, amount);
    }

    public void spawn(Location location, int count) {
        spawn(location, count, data);
    }

    public void spawn(Location location, int count, Object customData) {
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        Object payload = customData != null && particle.getDataType().isInstance(customData) ? customData : data;
        Location at = location.clone().add(shift);
        if (scatter.lengthSquared() > 0) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            at.add(random.nextDouble(-1, 1) * scatter.getX(), random.nextDouble(-1, 1) * scatter.getY(),
                    random.nextDouble(-1, 1) * scatter.getZ());
        }
        world.spawnParticle(particle, at, count, offsetX, offsetY, offsetZ, speed, payload, true);
    }

}

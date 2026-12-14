package mutestudio.mutestudio.task;

import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.VoteManager;
import mutestudio.mutestudio.service.ScheduleService;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.logging.Level;
import java.util.logging.Logger;

public final class EventTickTask extends BukkitRunnable {

    public static final long PERIOD_TICKS = 20L;

    private final EventManager events;
    private final VoteManager votes;
    private final ScheduleService schedule;
    private final Logger logger;

    public EventTickTask(EventManager events, VoteManager votes, ScheduleService schedule, Logger logger) {
        this.events = events;
        this.votes = votes;
        this.schedule = schedule;
        this.logger = logger;
    }

    @Override
    public void run() {
        try {
            events.tick();
            votes.tick();
            schedule.tick();
        } catch (RuntimeException exception) {
            logger.log(Level.SEVERE, "Ошибка в цикле ивентов", exception);
        }
    }
}

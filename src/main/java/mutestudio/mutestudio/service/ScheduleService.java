package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.ConfigManager;
import mutestudio.mutestudio.config.PluginSettings;
import mutestudio.mutestudio.manager.EventManager;
import mutestudio.mutestudio.manager.VoteManager;
import mutestudio.mutestudio.util.Randoms;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.logging.Logger;

public final class ScheduleService {

    private final ConfigManager configs;
    private final EventManager events;
    private final VoteManager votes;
    private final Logger logger;
    private PluginSettings.Schedule cachedSettings;
    private ZonedDateTime nextRun;

    public ScheduleService(ConfigManager configs, EventManager events, VoteManager votes, Logger logger) {
        this.configs = configs;
        this.events = events;
        this.votes = votes;
        this.logger = logger;
    }

    public void tick() {
        PluginSettings.Schedule settings = configs.get().settings().schedule();
        if (settings != cachedSettings) {
            cachedSettings = settings;
            nextRun = computeNext(settings, ZonedDateTime.now(settings.zone()));
        }
        if (!settings.enabled() || nextRun == null) {
            return;
        }
        ZonedDateTime now = ZonedDateTime.now(settings.zone());
        if (now.isBefore(nextRun)) {
            return;
        }
        nextRun = computeNext(settings, now.plusSeconds(1));
        fire(settings);
    }

    public Optional<Long> secondsUntilNext() {
        if (cachedSettings == null || !cachedSettings.enabled() || nextRun == null) {
            return Optional.empty();
        }
        return Optional.of(Math.max(0, Duration.between(ZonedDateTime.now(cachedSettings.zone()), nextRun).getSeconds()));
    }

    private void fire(PluginSettings.Schedule settings) {
        int total = settings.eventChance() + settings.voteChance();
        boolean voteMode = total > 0 && Randoms.between(1, total) > settings.eventChance();
        if (voteMode && votes.start()) {
            return;
        }
        events.startRandom().thenAccept(result -> {
            if (result != EventManager.StartResult.STARTED) {
                logger.info("Автозапуск ивента пропущен: " + result);
            }
        });
    }

    private static ZonedDateTime computeNext(PluginSettings.Schedule settings, ZonedDateTime from) {
        if (settings.times().isEmpty()) {
            return null;
        }
        LocalTime current = from.toLocalTime();
        for (LocalTime time : settings.times()) {
            if (!time.isBefore(current)) {
                return from.with(time).withNano(0);
            }
        }
        return from.plusDays(1).with(settings.times().get(0)).withNano(0);
    }
}

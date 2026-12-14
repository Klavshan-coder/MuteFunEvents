package mutestudio.mutestudio.util;

public final class TimeFormat {

    private static final int SECONDS_IN_MINUTE = 60;
    private static final int SECONDS_IN_HOUR = 3600;

    private TimeFormat() {
    }

    public static String pretty(long totalSeconds) {
        long seconds = Math.max(0, totalSeconds);
        long hours = seconds / SECONDS_IN_HOUR;
        long minutes = seconds % SECONDS_IN_HOUR / SECONDS_IN_MINUTE;
        long rest = seconds % SECONDS_IN_MINUTE;
        StringBuilder builder = new StringBuilder();
        if (hours > 0) {
            builder.append(hours).append(" ч. ");
        }
        if (minutes > 0) {
            builder.append(minutes).append(" мин. ");
        }
        if (rest > 0 || builder.isEmpty()) {
            builder.append(rest).append(" сек.");
        }
        return builder.toString().trim();
    }

}

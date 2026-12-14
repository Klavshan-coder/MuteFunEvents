package mutestudio.mutestudio.util;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class Randoms {

    private static final double PERCENT = 100.0;

    private Randoms() {
    }

    public static int between(int min, int max) {
        return min >= max ? min : ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    public static double between(double min, double max) {
        return min >= max ? min : ThreadLocalRandom.current().nextDouble(min, max);
    }

    public static boolean chance(double percent) {
        return percent >= PERCENT || ThreadLocalRandom.current().nextDouble(PERCENT) < percent;
    }

    public static <T> T pick(List<T> values) {
        return values.get(ThreadLocalRandom.current().nextInt(values.size()));
    }

    public static double nextDouble() {
        return ThreadLocalRandom.current().nextDouble();
    }
}

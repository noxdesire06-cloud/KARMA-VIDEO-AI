package ai.karma.video;

public final class KarmaTiming {
    public static final long MAX_DURATION_MS = 180_000;
    private static final int EXPORT_FPS = 24;

    private KarmaTiming() {}

    public static long[] boundaries(long duration, int count, long[] accents) {
        if (count < 1 || count > 120 || duration < count * 100L) {
            throw new IllegalArgumentException("La durée est trop courte pour ce nombre de scènes.");
        }
        long nominal = duration / count;
        long tolerance = Math.min(nominal / 3, 900);
        long minimum = Math.max(nominal / 2, 100);
        long[] result = new long[count + 1];
        result[count] = duration;
        for (int index = 1; index < count; index++) {
            long ideal = duration * index / count;
            long lower = Math.max(result[index - 1] + minimum, ideal - tolerance);
            long upper = Math.min(duration - (count - index) * minimum, ideal + tolerance);
            long best = Math.max(lower, Math.min(ideal, upper));
            long distance = Long.MAX_VALUE;
            for (long accent : accents) {
                if (accent >= lower && accent <= upper && Math.abs(accent - ideal) < distance) {
                    best = accent;
                    distance = Math.abs(accent - ideal);
                }
            }
            result[index] = best;
        }
        return result;
    }

    /** Quantize boundaries together so rounding never accumulates across stills. */
    public static long[] stillDurations(long duration, int count, long[] accents) {
        if (duration > MAX_DURATION_MS || count < 2 || count > 120 || duration < count * 250L) {
            throw new IllegalArgumentException("Prévois au moins 250 ms par image sur un morceau de 3 minutes maximum.");
        }
        long[] cuts = boundaries(duration, count, accents);
        long[] lengths = new long[count];
        for (int index = 0; index < count; index++) {
            lengths[index] = timeAtNearestFrame(cuts[index + 1]) - timeAtNearestFrame(cuts[index]);
        }
        return lengths;
    }

    private static long timeAtNearestFrame(long ms) {
        long frame = (ms * EXPORT_FPS + 500) / 1000;
        return (frame * 1000 + EXPORT_FPS / 2) / EXPORT_FPS;
    }
}

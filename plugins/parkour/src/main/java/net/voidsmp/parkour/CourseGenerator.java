package net.voidsmp.parkour;

import java.util.Random;

/** Produces an endless sequence of platforms whose jumps stay within sprint-jump range. */
final class CourseGenerator {

    record Platform(int index, int x, int y, int z, int half, boolean checkpoint) { }

    static final int CHECKPOINT_EVERY = 25;
    static final int MIN_Y = 70;
    static final int MAX_Y = 180;
    static final int MAX_LATERAL = 24;
    static final int START_Y = 100;

    private final Random random;
    private final int laneZ;

    CourseGenerator(long seed, int laneZ) {
        this.random = new Random(seed);
        this.laneZ = laneZ;
    }

    Platform first() {
        return new Platform(0, 0, START_Y, laneZ, 2, true);
    }

    Platform next(Platform previous) {
        int index = previous.index() + 1;
        boolean checkpoint = index % CHECKPOINT_EVERY == 0;
        int half = checkpoint ? 1 : pickHalf(index);
        int dy = pickRise(previous.y());
        int gap = pickGap(dy, index, half);
        int z = Math.clamp((long) previous.z() + pickShift(gap), laneZ - MAX_LATERAL, laneZ + MAX_LATERAL);
        int x = previous.x() + previous.half() + gap + 1 + half;
        return new Platform(index, x, previous.y() + dy, z, half, checkpoint);
    }

    /** Largest air gap allowed for a jump; landing on a wide platform permits the hardest jumps late on. */
    static int maxGap(int dy, int index, int half) {
        boolean expert = index >= 60 && half >= 1;
        if (dy > 0) {
            return expert ? 3 : index < 20 ? 1 : 2;
        }
        if (dy < 0) {
            return index < 20 ? 2 : index < 60 ? 3 : 4;
        }
        return expert ? 4 : index < 20 ? 2 : 3;
    }

    private int pickHalf(int index) {
        if (index < 15) {
            return 1;
        }
        double wide = index < 50 ? 0.5 : 0.2;
        return random.nextDouble() < wide ? 1 : 0;
    }

    private int pickRise(int y) {
        int dy = switch (random.nextInt(4)) {
            case 0 -> 1;
            case 1 -> -1;
            default -> 0;
        };
        if (y + dy > MAX_Y) {
            return -1;
        }
        return y + dy < MIN_Y ? 1 : dy;
    }

    private int pickGap(int dy, int index, int half) {
        int max = maxGap(dy, index, half);
        int min = index >= 60 ? Math.min(2, max) : 1;
        return min + random.nextInt(max - min + 1);
    }

    private int pickShift(int gap) {
        int range = gap >= 4 ? 0 : gap == 3 ? 1 : 2;
        return range == 0 ? 0 : random.nextInt(range * 2 + 1) - range;
    }
}

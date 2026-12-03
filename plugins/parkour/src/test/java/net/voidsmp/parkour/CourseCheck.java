package net.voidsmp.parkour;

import net.voidsmp.parkour.CourseGenerator.Platform;

/** Walks long generated courses and fails if any jump is out of range. */
public final class CourseCheck {

    private CourseCheck() { }

    public static void main(String[] args) {
        int jumps = 0;
        int hardest = 0;
        for (long seed = 0; seed < 200; seed++) {
            int lane = (int) (seed * 300);
            CourseGenerator generator = new CourseGenerator(seed, lane);
            Platform previous = generator.first();
            for (int i = 0; i < 5000; i++) {
                Platform next = generator.next(previous);
                int gap = (next.x() - next.half()) - (previous.x() + previous.half()) - 1;
                int rise = next.y() - previous.y();
                int shift = Math.abs(next.z() - previous.z());
                require(gap >= 1 && gap <= CourseGenerator.maxGap(rise, next.index(), next.half()), "gap", seed, next);
                require(gap <= (rise > 0 ? 3 : 4), "physical gap", seed, next);
                require(Math.abs(rise) <= 1, "rise", seed, next);
                require(shift <= (gap >= 4 ? 0 : gap == 3 ? 1 : 2), "shift", seed, next);
                require(next.y() >= CourseGenerator.MIN_Y && next.y() <= CourseGenerator.MAX_Y, "height", seed, next);
                require(Math.abs(next.z() - lane) <= CourseGenerator.MAX_LATERAL, "lane", seed, next);
                require(next.checkpoint() == (next.index() % CourseGenerator.CHECKPOINT_EVERY == 0), "checkpoint", seed, next);
                hardest = Math.max(hardest, gap);
                previous = next;
                jumps++;
            }
        }
        System.out.println("OK: " + jumps + " jumps checked, widest gap " + hardest);
    }

    private static void require(boolean condition, String rule, long seed, Platform platform) {
        if (!condition) {
            throw new IllegalStateException(rule + " violated, seed " + seed + ": " + platform);
        }
    }
}

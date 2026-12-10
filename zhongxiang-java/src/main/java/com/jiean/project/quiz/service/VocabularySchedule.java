package com.jiean.project.quiz.service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/** 产品采用的递增间隔，不声称是遗忘曲线的唯一或精确公式。 @author ekko */
public final class VocabularySchedule {
    public static final int MAX_STAGE = 7;
    public static final Duration RETRY_DELAY = Duration.ofMinutes(10);
    private static final List<Duration> INTERVALS =
            List.of(
                    RETRY_DELAY,
                    Duration.ofDays(1),
                    Duration.ofDays(2),
                    Duration.ofDays(4),
                    Duration.ofDays(7),
                    Duration.ofDays(15),
                    Duration.ofDays(30));

    private VocabularySchedule() {}

    public static int stage(int previous, boolean correct) {
        return correct ? Math.min(previous + 1, MAX_STAGE) : 0;
    }

    public static OffsetDateTime next(int stage, OffsetDateTime now) {
        return now.plus(stage == 0 ? RETRY_DELAY : INTERVALS.get(stage - 1));
    }
}

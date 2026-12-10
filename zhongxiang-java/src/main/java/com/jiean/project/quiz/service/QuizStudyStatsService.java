package com.jiean.project.quiz.service;

import com.jiean.project.common.util.IsoTime;
import com.jiean.project.quiz.mapper.QuizStudyStatsMapper;
import com.jiean.project.quiz.vo.QuizStudyStatsVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 汇总本人题库最近七天数据，为无作答日期补零。 @author ekko */
@Service
@RequiredArgsConstructor
public class QuizStudyStatsService {
    private static final int TREND_DAYS = 7;
    private static final ZoneId STUDY_ZONE = ZoneId.of("Asia/Shanghai");
    private final QuizStudyStatsMapper mapper;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public QuizStudyStatsVO stats(String owner) {
        LocalDate today = LocalDate.now(STUDY_ZONE);
        LocalDate start = today.minusDays(TREND_DAYS - 1);
        var totals = mapper.totals(owner, today);
        // 北京时间整点对应到 UTC 文本，和入库格式一致，区间比较才成立。
        String from = IsoTime.utc(start.atStartOfDay(STUDY_ZONE).toOffsetDateTime());
        String to = IsoTime.utc(today.plusDays(1).atStartOfDay(STUDY_ZONE).toOffsetDateTime());
        var records =
                mapper.days(owner, start, today, from, to).stream()
                        .collect(Collectors.toMap(QuizStudyStatsVO.Day::date, Function.identity()));
        var days =
                start.datesUntil(today.plusDays(1))
                        .map(
                                date ->
                                        records.getOrDefault(
                                                date, new QuizStudyStatsVO.Day(date, 0, 0)))
                        .toList();
        return new QuizStudyStatsVO(
                totals.totalQuestions(), totals.wrongQuestions(), totals.todayAnswered(), days);
    }
}

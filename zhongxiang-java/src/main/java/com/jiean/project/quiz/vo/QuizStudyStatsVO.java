package com.jiean.project.quiz.vo;

import java.time.LocalDate;
import java.util.List;

/** 首页题量、曾答错题量与上海日期每日作答次数。 @author ekko */
public record QuizStudyStatsVO(
        long totalQuestions, long wrongQuestions, long todayAnswered, List<Day> days) {
    /** 每日作答次数，同一道题跨次练习分别计数。 @author ekko */
    public record Day(LocalDate date, long answered, long wrong) {}
}

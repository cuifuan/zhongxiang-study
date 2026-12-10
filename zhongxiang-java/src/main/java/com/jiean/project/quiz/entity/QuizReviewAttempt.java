package com.jiean.project.quiz.entity;

import lombok.Data;

/**
 * 一次复测的原始判定与作答，用于追溯是否真掌握。
 *
 * @author ekko
 */
@Data
public class QuizReviewAttempt {
    private Long id;
    private Long taskId;
    private String userId;
    private String verdict;
    private Boolean crossDay;
    private String context;
    private String answer;
    private String criterion;
    private String note;
    private String nextStart;
    private String attemptedAt;
}

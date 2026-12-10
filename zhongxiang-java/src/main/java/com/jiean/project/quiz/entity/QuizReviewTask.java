package com.jiean.project.quiz.entity;

import lombok.Data;

import java.time.LocalDate;

/**
 * 待复测任务：一条对应一个考点或一道题，无 Q 题号时 questionId 为空。
 *
 * @author ekko
 */
@Data
public class QuizReviewTask {
    private Long id;
    private String userId;
    private Long bankId;
    private Long questionId;
    private String title;
    private String category;
    private String subcategory;
    private String criterion;
    private String context;
    private String status;
    private String lastVerdict;
    private Boolean crossDay;
    private Integer reviewCount;
    private LocalDate dueDate;
    private String nextReviewAt;
    private String lastAttemptAt;
    private String sourceRef;
}

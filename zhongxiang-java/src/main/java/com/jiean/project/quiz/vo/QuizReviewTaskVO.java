package com.jiean.project.quiz.vo;

import lombok.Data;

import java.time.LocalDate;

/**
 * 待复测任务视图：任务字段，加上题目原文与解析，供 AI 直接出题与批改。
 *
 * @author ekko
 */
@Data
public class QuizReviewTaskVO {
    private Long id;
    private Long questionId;
    private String questionCode;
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

    /** 题目题干；无 Q 题号的口述复测项为空。 */
    private String stem;

    /** 题目解析；判据与易错点。 */
    private String explanation;
}

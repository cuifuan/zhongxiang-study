package com.jiean.project.quiz.entity;

import lombok.Data;

/**
 * 账号对单个助记词的掌握状态与复习计划。
 *
 * @author ekko
 */
@Data
public class QuizMnemonicProgress {
    private String userId;
    private Long mnemonicId;
    private String status;
    private Integer wrongCount;
    private Integer reviewCount;
    private String lastRatedAt;
    private String nextReviewAt;
}

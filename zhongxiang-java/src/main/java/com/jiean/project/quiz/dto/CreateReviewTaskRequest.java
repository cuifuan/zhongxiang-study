package com.jiean.project.quiz.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * 新建待复测任务的请求；questionId 为空表示无 Q 题号的口述复测项。
 *
 * @author ekko
 */
@Data
public class CreateReviewTaskRequest {
    /** 考点或复测项名称，必填。 */
    private String title;

    private String category;

    private String subcategory;

    /** 待验证什么：判据、易错点。 */
    private String criterion;

    /** 下一次该换什么情境，避免原样重复。 */
    private String context;

    private Long questionId;

    private Long bankId;

    /** 不填则视为立即到期。 */
    private LocalDate dueDate;

    /** 来源说明，如「错题记录.md#2026-12-07」。 */
    private String sourceRef;
}

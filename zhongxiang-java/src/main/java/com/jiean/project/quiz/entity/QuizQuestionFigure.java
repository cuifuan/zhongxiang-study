package com.jiean.project.quiz.entity;

import lombok.Data;

/**
 * 题目与统一文件资源的关联。
 *
 * @author ekko
 */
@Data
public class QuizQuestionFigure {
    private Long questionId;
    private Long fileId;
    private String caption;
    private Integer sortOrder;
}

package com.jiean.project.quiz.vo;

/**
 * 题图资源标识、说明和展示顺序；不暴露存储密钥或固定域名。
 *
 * @author ekko
 */
public record QuizFigureVO(long questionId, long fileId, String caption, int sortOrder) {}

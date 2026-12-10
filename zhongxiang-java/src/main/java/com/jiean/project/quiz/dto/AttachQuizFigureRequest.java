package com.jiean.project.quiz.dto;

/**
 * 将已上传图片关联到题目的请求。
 *
 * @author ekko
 */
public record AttachQuizFigureRequest(long fileId, String caption) {}

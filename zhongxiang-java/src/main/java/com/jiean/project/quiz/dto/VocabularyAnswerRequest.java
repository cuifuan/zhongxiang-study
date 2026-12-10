package com.jiean.project.quiz.dto;

/** 提交当前题目的选项，不接受客户端传入正确答案。 @author ekko */
public record VocabularyAnswerRequest(String optionKey) {}

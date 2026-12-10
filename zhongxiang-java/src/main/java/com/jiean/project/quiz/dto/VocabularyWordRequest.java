package com.jiean.project.quiz.dto;

/** 新增或编辑单词及可选解析，兼容旧的四字段导入请求。 @author ekko */
public record VocabularyWordRequest(
        String english, String meaning, String category, Boolean enabled, String explanation) {
    public VocabularyWordRequest(String english, String meaning, String category, Boolean enabled) {
        this(english, meaning, category, enabled, "");
    }
}

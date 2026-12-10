package com.jiean.project.quiz.dto;

import java.util.List;

/** 四选一题目的保存内容，选项依次为A至D。已有题目可只提交分类和解析。 @author ekko */
public record SaveBankQuestionRequest(
        String stem,
        String category,
        String explanation,
        List<String> options,
        String correctOption) {}

package com.jiean.project.quiz.vo;

import lombok.Data;

import java.util.List;

/**
 * 助记词条目与当前账号进度的合并视图。
 *
 * @author ekko
 */
@Data
public class QuizMnemonicVO {
    private Long id;
    private Integer seq;
    private String category;
    private String keyword;
    private String mnemonic;
    private List<String> terms;
    private String pitfalls;
    private Integer examWeight;
    /** 未评价过的条目该字段为空。 */
    private String status;
    private Integer wrongCount;
    private Integer reviewCount;
    private String lastRatedAt;
    private String nextReviewAt;
}

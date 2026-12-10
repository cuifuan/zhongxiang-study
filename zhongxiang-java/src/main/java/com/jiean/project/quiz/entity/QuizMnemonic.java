package com.jiean.project.quiz.entity;

import lombok.Data;

/**
 * 助记词条目，对应题库下的速记清单。
 *
 * @author ekko
 */
@Data
public class QuizMnemonic {
    private Long id;
    private String bankCode;
    private Integer seq;
    private String category;
    private String keyword;
    private String mnemonic;
    /** 答案要点，数据库存 JSON 数组文本，由服务层解析。 */
    private String terms;
    private String pitfalls;
    private Integer examWeight;
    private String status;
}

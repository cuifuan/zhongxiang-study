package com.jiean.project.quiz.dto;

import lombok.Data;

import java.util.List;

/**
 * 改写助记词标准答案的请求：助记与要点。
 *
 * @author ekko
 */
@Data
public class UpdateMnemonicAnswerRequest {
    /** 助记，留空表示这条没有口诀。 */
    private String mnemonic;

    /** 答案要点，一项一条；空白行会被忽略。 */
    private List<String> terms;
}

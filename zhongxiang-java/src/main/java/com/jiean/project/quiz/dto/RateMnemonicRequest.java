package com.jiean.project.quiz.dto;

import lombok.Data;

/**
 * 助记词自评请求。
 *
 * @author ekko
 */
@Data
public class RateMnemonicRequest {
    /** 取值见 MnemonicConstants.RATE_STATUSES：known、fuzzy、unknown。 */
    private String status;
}

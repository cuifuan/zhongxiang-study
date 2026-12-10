package com.jiean.project.quiz.constant;

import java.util.List;
import java.util.Set;

/**
 * 助记词训练的状态取值与间隔复习规则。
 *
 * @author ekko
 */
public final class MnemonicConstants {
    private MnemonicConstants() {}

    /** 掌握：不再进入今日待复习。 */
    public static final String STATUS_KNOWN = "known";

    /** 模糊：要点答不全，按间隔继续复习。 */
    public static final String STATUS_FUZZY = "fuzzy";

    /** 不会：计入错误次数并按间隔继续复习。 */
    public static final String STATUS_UNKNOWN = "unknown";

    /** 允许提交的三种自评结果。 */
    public static final Set<String> RATE_STATUSES = Set.of(STATUS_KNOWN, STATUS_FUZZY, STATUS_UNKNOWN);

    /** 间隔复习天数，按第几次评价取值；超出最后一档后固定为最后一档。 */
    public static final List<Integer> REVIEW_INTERVAL_DAYS = List.of(1, 3, 7, 14, 30);

    /** quiz_mnemonic.status 中表示可训练的状态值。 */
    public static final String ITEM_ACTIVE = "active";

    /** 助记的字数上限，与 quiz_mnemonic.mnemonic 的 varchar(200) 保持一致。 */
    public static final int MNEMONIC_MAX_LENGTH = 200;

    /** 单条答案要点的字数上限，避免把整段笔记写进一条要点。 */
    public static final int TERM_MAX_LENGTH = 200;
}

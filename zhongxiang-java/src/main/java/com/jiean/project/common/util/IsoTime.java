package com.jiean.project.common.util;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 时间入库格式：固定宽度的 UTC ISO-8601 文本（秒级精度）。
 *
 * <p>SQLite 没有时间类型，统一存文本。固定到秒、固定 UTC，才能让 SQL 里的字符串比较
 * 与日期截断得到正确结果；前端直接 {@code new Date(value)} 也能解析。
 *
 * @author ekko
 */
public final class IsoTime {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private IsoTime() {}

    public static String now() {
        return utc(OffsetDateTime.now(ZoneOffset.UTC));
    }

    public static String utc(OffsetDateTime time) {
        return time == null ? null : time.withOffsetSameInstant(ZoneOffset.UTC).format(FORMAT);
    }

    /** 解析入库格式；不能解析时返回 null，用于兼容历史空值。 */
    public static OffsetDateTime parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return OffsetDateTime.ofInstant(Instant.parse(text.trim()), ZoneOffset.UTC);
    }
}

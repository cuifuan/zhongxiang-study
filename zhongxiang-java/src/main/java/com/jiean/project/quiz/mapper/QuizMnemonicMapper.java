package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.entity.QuizMnemonic;
import com.jiean.project.quiz.entity.QuizMnemonicProgress;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 访问题库助记词条目与账号复习进度。
 *
 * <p>进度表只存助记词 uuid；查询时联回题库拿条目编号，接口对前端保持不变。
 *
 * @author ekko
 */
@Mapper
public interface QuizMnemonicMapper {
    /** 某题库下全部可训练条目，按原题号排序。 */
    @Select(
            """
            SELECT id, bank_code, seq, category, keyword, mnemonic, terms, pitfalls,
                   exam_weight, status
            FROM quiz_mnemonic
            WHERE bank_code = #{bankCode} AND status = 'active'
            ORDER BY seq
            """)
    List<QuizMnemonic> items(@Param("bankCode") String bankCode);

    /** 按主键取单条，同时校验题库归属，防止跨题库提交。 */
    @Select(
            """
            SELECT id, bank_code, seq, category, keyword, mnemonic, terms, pitfalls,
                   exam_weight, status
            FROM quiz_mnemonic
            WHERE id = #{id} AND bank_code = #{bankCode} AND status = 'active'
            """)
    QuizMnemonic item(@Param("id") long id, @Param("bankCode") String bankCode);

    /** 当前账号在全部条目上的进度，未评价过的条目不会出现在结果中。 */
    @Select(
            """
            SELECT p.user_id, m.id AS mnemonic_id, p.status, p.wrong_count, p.review_count,
                   p.last_rated_at, p.next_review_at
            FROM quiz_mnemonic_progress p
            JOIN quiz_mnemonic m ON m.uuid = p.mnemonic_uuid
            WHERE p.user_id = #{userId}
            """)
    List<QuizMnemonicProgress> progress(@Param("userId") String userId);

    /** 当前账号在单条上的进度，未评价过时返回 null。 */
    @Select(
            """
            SELECT p.user_id, m.id AS mnemonic_id, p.status, p.wrong_count, p.review_count,
                   p.last_rated_at, p.next_review_at
            FROM quiz_mnemonic_progress p
            JOIN quiz_mnemonic m ON m.uuid = p.mnemonic_uuid
            WHERE p.user_id = #{userId} AND m.id = #{mnemonicId}
            """)
    QuizMnemonicProgress progressOf(
            @Param("userId") String userId, @Param("mnemonicId") long mnemonicId);

    /** 写入或覆盖一条进度，同一账号同一条目只保留一行。 */
    @Insert(
            """
            INSERT INTO quiz_mnemonic_progress
                (user_id, mnemonic_uuid, status, wrong_count, review_count,
                 last_rated_at, next_review_at)
            VALUES
                (#{userId}, (SELECT uuid FROM quiz_mnemonic WHERE id = #{mnemonicId}),
                 #{status}, #{wrongCount}, #{reviewCount},
                 #{lastRatedAt}, #{nextReviewAt})
            ON CONFLICT (user_id, mnemonic_uuid) DO UPDATE SET
                status = excluded.status,
                wrong_count = excluded.wrong_count,
                review_count = excluded.review_count,
                last_rated_at = excluded.last_rated_at,
                next_review_at = excluded.next_review_at,
                updated_at = strftime('%Y-%m-%dT%H:%M:%SZ','now')
            """)
    int upsert(QuizMnemonicProgress progress);

    /** 清空当前账号的全部助记词进度，返回删除行数。 */
    @Delete("DELETE FROM quiz_mnemonic_progress WHERE user_id = #{userId}")
    int reset(@Param("userId") String userId);

    /** 改写条目的标准答案，返回影响行数；题库归属与上架状态一并校验。 */
    @Update(
            """
            UPDATE quiz_mnemonic
            SET mnemonic = #{mnemonic}, terms = #{terms},
                updated_at = strftime('%Y-%m-%dT%H:%M:%SZ','now')
            WHERE id = #{id} AND bank_code = #{bankCode} AND status = 'active'
            """)
    int updateAnswer(
            @Param("id") long id,
            @Param("bankCode") String bankCode,
            @Param("mnemonic") String mnemonic,
            @Param("terms") String terms);
}

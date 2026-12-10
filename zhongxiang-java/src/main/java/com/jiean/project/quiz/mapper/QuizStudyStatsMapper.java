package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.vo.QuizStudyStatsVO;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/** 只读统计当前账号拥有题库与本人实际作答，不含未提交题目。 @author ekko */
@Repository
@RequiredArgsConstructor
public class QuizStudyStatsMapper {
    private final JdbcTemplate jdbc;

    /**
     * 题目与词汇统一用 {@code 类型:uuid} 做键，避免题库与词汇编号撞车。
     * 日期按北京时间切分：作答时间存 UTC，展示与统计时 +8 小时。
     */
    private static final String OWNED_QUESTIONS =
            """
        WITH owned_questions AS (
            SELECT 'choice:' || q.uuid AS key FROM quiz_question q
            JOIN quiz_bank b ON b.id=q.bank_id
            WHERE b.owner_id=? AND b.bank_type='choice' AND q.status='active'
            UNION ALL
            SELECT 'word:' || w.uuid FROM quiz_word w JOIN quiz_bank b ON b.id=w.bank_id
            WHERE w.enabled AND b.owner_id=? AND b.bank_type='vocabulary'
        ), attempts AS (
            SELECT 'choice:' || i.question_uuid AS key,
                   CASE WHEN s.legacy_imported THEN NULL
                        WHEN s.mode='ai_dialogue' THEN s.practice_date || 'T00:00:00Z'
                        ELSE i.answered_at END AS answered_at,
                   CASE WHEN i.is_correct THEN 0 ELSE 1 END AS wrong
            FROM quiz_practice_item i JOIN quiz_practice_session s ON s.id=i.session_id
            JOIN quiz_bank b ON b.code=s.bank_code
            WHERE s.user_id=? AND b.owner_id=? AND i.selected_option IS NOT NULL
              AND (s.mode NOT IN ('chapter_test','module_test','mock') OR s.status='finished')
            UNION ALL
            SELECT 'word:' || w.uuid, a.answered_at,
                   CASE WHEN a.selected_option=a.correct_option THEN 0 ELSE 1 END
            FROM quiz_word_attempt a JOIN quiz_word w ON w.uuid=a.word_uuid
            WHERE a.owner_id=? AND a.answered_at IS NOT NULL AND NOT a.cancelled
        ), visible_attempts AS (
            SELECT a.* FROM attempts a JOIN owned_questions q ON q.key=a.key
        )
        """;

    public QuizStudyStatsVO totals(String owner, LocalDate today) {
        return jdbc.queryForObject(
                OWNED_QUESTIONS
                        + """
            SELECT (SELECT count(*) FROM owned_questions) AS total,
                   count(DISTINCT CASE WHEN wrong=1 THEN key END) AS wrong,
                   coalesce(sum(CASE WHEN date(answered_at,'+8 hours')=? THEN 1 ELSE 0 END),0) AS today
            FROM visible_attempts
            """,
                (rs, row) ->
                        new QuizStudyStatsVO(
                                rs.getLong("total"),
                                rs.getLong("wrong"),
                                rs.getLong("today"),
                                List.of()),
                owner,
                owner,
                owner,
                owner,
                owner,
                today);
    }

    public List<QuizStudyStatsVO.Day> days(
            String owner, LocalDate start, LocalDate end, String fromIso, String toIso) {
        return jdbc.query(
                OWNED_QUESTIONS
                        + """
            SELECT date(answered_at,'+8 hours') AS day,
                   count(*) AS answered,
                   coalesce(sum(CASE WHEN wrong=1 THEN 1 ELSE 0 END),0) AS wrong
            FROM visible_attempts
            WHERE answered_at >= ? AND answered_at < ?
            GROUP BY day ORDER BY day
            """,
                (rs, row) ->
                        new QuizStudyStatsVO.Day(
                                rs.getObject("day", LocalDate.class),
                                rs.getLong("answered"),
                                rs.getLong("wrong")),
                owner,
                owner,
                owner,
                owner,
                owner,
                fromIso,
                toIso);
    }
}

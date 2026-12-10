package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.entity.VocabularyAttempt;
import com.jiean.project.quiz.enums.VocabularyDirection;
import com.jiean.project.quiz.vo.*;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

/**
 * 单词库、账号进度、题目快照与双向复习状态的固定SQL。
 *
 * <p>词条在题库文件里，进度在个人文件里，两者用 uuid 关联；时间统一存
 * {@code yyyy-MM-dd'T'HH:mm:ss'Z'} 文本，字符串比较即时间比较。
 *
 * @author ekko
 */
@Repository
@RequiredArgsConstructor
public class VocabularyMapper {
    private final JdbcTemplate jdbc;
    private static final String WORD_FILTER =
            """
             WHERE bank_id=? AND (instr(lower(english),lower(?))>0 OR instr(meaning,?)>0)
            """;

    public List<VocabularyWordVO> words(long bank) {
        return jdbc.query(
                "SELECT * FROM quiz_word WHERE bank_id=? AND enabled ORDER BY id",
                this::mapWord,
                bank);
    }

    public List<VocabularyWordVO> page(long bank, String keyword, int limit, int offset) {
        return jdbc.query(
                "SELECT * FROM quiz_word" + WORD_FILTER + " ORDER BY id DESC LIMIT ? OFFSET ?",
                this::mapWord,
                bank,
                keyword,
                keyword,
                limit,
                offset);
    }

    public long count(long bank, String keyword) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM quiz_word" + WORD_FILTER, Long.class, bank, keyword, keyword);
    }

    public VocabularyWordVO word(long bank, long id) {
        var rows =
                jdbc.query(
                        "SELECT * FROM quiz_word WHERE id=? AND bank_id=?",
                        this::mapWord,
                        id,
                        bank);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private VocabularyWordVO mapWord(ResultSet rs, int row) throws SQLException {
        return new VocabularyWordVO(
                rs.getLong("id"),
                rs.getString("english"),
                rs.getString("meaning"),
                rs.getString("category"),
                rs.getBoolean("enabled"),
                rs.getString("explanation"));
    }

    public VocabularyWordVO insert(
            long bank, String english, String meaning, String category, boolean enabled) {
        return jdbc.queryForObject(
                "INSERT INTO quiz_word(bank_id,english,meaning,category,enabled) VALUES(?,?,?,?,?)"
                        + " RETURNING *",
                this::mapWord,
                bank,
                english,
                meaning,
                category,
                enabled);
    }

    public String explanation(long word) {
        return jdbc.queryForObject(
                "SELECT explanation FROM quiz_word WHERE id=?", String.class, word);
    }

    public void explanation(long word, String text) {
        jdbc.update(
                "UPDATE quiz_word SET explanation=?,"
                        + "updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now') WHERE id=?",
                text,
                word);
    }

    public boolean insertIfAbsent(long bank, String english, String meaning, String category) {
        return jdbc.update(
                        "INSERT INTO quiz_word(bank_id,english,meaning,category) VALUES(?,?,?,?) ON"
                                + " CONFLICT(bank_id,english) DO NOTHING",
                        bank,
                        english,
                        meaning,
                        category)
                == 1;
    }

    public void update(
            long id,
            String english,
            String meaning,
            String category,
            boolean enabled,
            boolean changed) {
        jdbc.update(
                "UPDATE quiz_word SET"
                    + " english=?,meaning=?,category=?,enabled=?,"
                    + "updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now') WHERE id=?",
                english,
                meaning,
                category,
                enabled,
                id);
        jdbc.update(
                "UPDATE quiz_word_attempt SET cancelled=1 WHERE"
                        + " word_uuid=(SELECT uuid FROM quiz_word WHERE id=?) AND selected_option IS"
                        + " NULL",
                id);
        if (changed) {
            jdbc.update(
                    "UPDATE quiz_word_progress SET"
                            + " stage=0,next_review_at=strftime('%Y-%m-%dT%H:%M:%SZ','now') WHERE"
                            + " word_uuid=(SELECT uuid FROM quiz_word WHERE id=?)",
                    id);
        }
    }

    public void lockOwner(String owner) {
        jdbc.queryForObject(
                "SELECT user_id FROM sys_userinfo WHERE user_id=?", String.class, owner);
    }

    public VocabularyWorkspaceVO workspace(
            long bank,
            String owner,
            VocabularyDirection direction,
            String now,
            VocabularyQuestionVO question) {
        return jdbc.queryForObject(
                """
            SELECT count(*) AS total,
                   sum(CASE WHEN p.owner_id IS NULL THEN 1 ELSE 0 END) AS fresh,
                   sum(CASE WHEN p.next_review_at<=? THEN 1 ELSE 0 END) AS due,
                   sum(CASE WHEN p.owner_id IS NOT NULL THEN 1 ELSE 0 END) AS reviewed,
                   min(p.next_review_at) AS next_review
            FROM quiz_word w LEFT JOIN quiz_word_progress p
              ON p.word_uuid=w.uuid AND p.owner_id=? AND p.direction=?
            WHERE w.bank_id=? AND w.enabled
            """,
                (rs, n) ->
                        new VocabularyWorkspaceVO(
                                direction,
                                rs.getLong("total"),
                                rs.getLong("fresh"),
                                rs.getLong("due"),
                                rs.getLong("reviewed"),
                                rs.getString("next_review"),
                                question),
                now,
                owner,
                direction.name(),
                bank);
    }

    public Long nextWord(long bank, String owner, VocabularyDirection direction, String now) {
        var rows =
                jdbc.queryForList(
                        """
            SELECT w.id FROM quiz_word w LEFT JOIN quiz_word_progress p
              ON p.word_uuid=w.uuid AND p.owner_id=? AND p.direction=?
            WHERE w.bank_id=? AND w.enabled AND (p.owner_id IS NULL OR p.next_review_at<=?)
            ORDER BY (p.owner_id IS NULL),(p.next_review_at IS NULL),p.next_review_at,w.id LIMIT 1
            """,
                        Long.class,
                        owner,
                        direction.name(),
                        bank,
                        now);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public VocabularyAttempt open(long bank, String owner, VocabularyDirection direction) {
        var rows =
                jdbc.query(
                        "SELECT a.*,w.id AS word_id FROM quiz_word_attempt a"
                            + " JOIN quiz_word w ON w.uuid=a.word_uuid"
                            + " WHERE a.owner_id=? AND a.direction=? AND a.bank_code=?"
                            + " AND a.selected_option IS NULL AND NOT a.cancelled ORDER BY a.served_at"
                            + " LIMIT 1",
                        this::mapAttempt,
                        owner,
                        direction.name(),
                        bankCode(bank));
        return rows.isEmpty() ? null : rows.get(0);
    }

    public VocabularyAttempt attempt(long bank, String owner, UUID id) {
        var rows =
                jdbc.query(
                        "SELECT a.*,w.id AS word_id FROM quiz_word_attempt a"
                                + " JOIN quiz_word w ON w.uuid=a.word_uuid"
                                + " WHERE a.owner_id=? AND a.id=? AND a.bank_code=?",
                        this::mapAttempt,
                        owner,
                        id.toString(),
                        bankCode(bank));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private VocabularyAttempt mapAttempt(ResultSet rs, int row) throws SQLException {
        return new VocabularyAttempt(
                UUID.fromString(rs.getString("id")),
                rs.getString("owner_id"),
                rs.getLong("word_id"),
                VocabularyDirection.valueOf(rs.getString("direction")),
                rs.getString("english"),
                rs.getString("meaning"),
                rs.getString("category"),
                rs.getString("options"),
                rs.getString("correct_option"),
                rs.getString("selected_option"),
                rs.getBoolean("cancelled"),
                rs.getString("next_review_at"),
                (Integer) rs.getObject("result_stage"));
    }

    public void createAttempt(
            long bank,
            UUID id,
            String owner,
            VocabularyWordVO word,
            VocabularyDirection direction,
            String options,
            String correct) {
        jdbc.update(
                """
            INSERT INTO quiz_word_attempt(bank_code,id,owner_id,word_uuid,direction,english,meaning,category,options,correct_option)
            VALUES(?,?,?,(SELECT uuid FROM quiz_word WHERE id=?),?,?,?,?,?,?)
            """,
                bankCode(bank),
                id.toString(),
                owner,
                word.id(),
                direction.name(),
                word.english(),
                word.meaning(),
                word.category(),
                options,
                correct);
    }

    public int previousStage(String owner, long word, VocabularyDirection direction) {
        var rows =
                jdbc.queryForList(
                        "SELECT stage FROM quiz_word_progress WHERE owner_id=? AND"
                                + " word_uuid=(SELECT uuid FROM quiz_word WHERE id=?) AND"
                                + " direction=?",
                        Integer.class,
                        owner,
                        word,
                        direction.name());
        return rows.isEmpty() ? 0 : rows.get(0);
    }

    public void answer(
            VocabularyAttempt attempt,
            String selected,
            int stage,
            String now,
            String next,
            boolean correct) {
        jdbc.update(
                """
            INSERT INTO quiz_word_progress(owner_id,word_uuid,direction,stage,next_review_at,last_review_at,correct_count,wrong_count)
            VALUES(?,(SELECT uuid FROM quiz_word WHERE id=?),?,?,?,?,?,?) ON CONFLICT(owner_id,word_uuid,direction) DO UPDATE
            SET stage=excluded.stage,next_review_at=excluded.next_review_at,last_review_at=excluded.last_review_at,
                correct_count=quiz_word_progress.correct_count+excluded.correct_count,
                wrong_count=quiz_word_progress.wrong_count+excluded.wrong_count
            """,
                attempt.ownerId(),
                attempt.wordId(),
                attempt.direction().name(),
                stage,
                next,
                now,
                correct ? 1 : 0,
                correct ? 0 : 1);
        jdbc.update(
                "UPDATE quiz_word_attempt SET"
                    + " selected_option=?,answered_at=?,next_review_at=?,result_stage=? WHERE id=?",
                selected,
                now,
                next,
                stage,
                attempt.id().toString());
    }

    private String bankCode(long bank) {
        return jdbc.queryForObject("SELECT code FROM quiz_bank WHERE id=?", String.class, bank);
    }
}

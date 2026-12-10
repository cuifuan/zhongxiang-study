package com.jiean.project.quiz.mapper;

import com.jiean.project.quiz.dto.SaveBankQuestionRequest;
import com.jiean.project.quiz.vo.QuestionBankVO;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/** 账号题库的固定SQL，所有查询和写入都带所有权条件。 @author ekko */
@Repository
@RequiredArgsConstructor
public class QuestionBankMapper {
    private final JdbcTemplate jdbc;

    public List<QuestionBankVO> list(String owner) {
        return jdbc.query(
                "SELECT id,name,bank_type,code FROM quiz_bank WHERE owner_id=? ORDER BY id",
                (rs, n) ->
                        new QuestionBankVO(
                                rs.getLong("id"),
                                rs.getString("name"),
                                rs.getString("bank_type"),
                                rs.getString("code")),
                owner);
    }

    public QuestionBankVO create(String owner, String code, String name) {
        return jdbc.queryForObject(
                "INSERT INTO quiz_bank(code,name,owner_id) VALUES(?,?,?) RETURNING"
                        + " id,name,bank_type,code",
                (rs, n) ->
                        new QuestionBankVO(
                                rs.getLong("id"),
                                rs.getString("name"),
                                rs.getString("bank_type"),
                                rs.getString("code")),
                code,
                name,
                owner);
    }

    public Long bankForQuestion(long question) {
        var rows =
                jdbc.queryForList(
                        "SELECT bank_id FROM quiz_question WHERE id=?", Long.class, question);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public long insert(long bank, String uuid, String code, SaveBankQuestionRequest body) {
        return jdbc.queryForObject(
                "INSERT INTO"
                        + " quiz_question(uuid,bank_id,code,stem,category,explanation,difficulty,status)"
                        + " VALUES(?,?,?,?,?,?,'medium','active') RETURNING id",
                Long.class,
                uuid,
                bank,
                code,
                body.stem(),
                body.category(),
                body.explanation());
    }

    public int update(long bank, long id, SaveBankQuestionRequest body) {
        return jdbc.update(
                "UPDATE quiz_question SET"
                    + " stem=?,category=?,explanation=?,"
                    + "updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now') WHERE id=? AND bank_id=?",
                body.stem(),
                body.category(),
                body.explanation(),
                id,
                bank);
    }

    public boolean hasPractice(long question) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM quiz_practice_item i WHERE"
                                + " i.question_uuid=(SELECT uuid FROM quiz_question WHERE id=?))",
                        Boolean.class,
                        question));
    }

    public int updateCategoryAndExplanation(long bank, long id, String category, String explanation) {
        return jdbc.update(
                "UPDATE quiz_question SET category=?,explanation=?,"
                        + "updated_at=strftime('%Y-%m-%dT%H:%M:%SZ','now')"
                        + " WHERE id=? AND bank_id=?",
                category,
                explanation,
                id,
                bank);
    }

    public void options(long question, List<String> options, String correct) {
        jdbc.update("DELETE FROM quiz_question_option WHERE question_id=?", question);
        var keys = List.of("A", "B", "C", "D");
        for (int i = 0; i < keys.size(); i++) {
            jdbc.update(
                    "INSERT INTO"
                        + " quiz_question_option(question_id,option_key,content,is_correct,sort_order)"
                        + " VALUES(?,?,?,?,?)",
                    question,
                    keys.get(i),
                    options.get(i),
                    keys.get(i).equals(correct),
                    i + 1);
        }
    }
}

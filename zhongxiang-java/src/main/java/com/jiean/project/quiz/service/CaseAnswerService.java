package com.jiean.project.quiz.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiean.project.quiz.dto.SaveCaseAnswerRequest;
import com.jiean.project.quiz.mapper.CaseAnswerMapper;
import com.jiean.project.quiz.vo.CaseQuestionVO;
import com.jiean.project.quiz.vo.CaseTodayVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/**
 * 案例小题作答：清单查询、提交落库、当日统计。
 *
 * @author ekko
 */
@Service
@RequiredArgsConstructor
public class CaseAnswerService {
    private static final int MAX_ANSWER_LENGTH = 20000;

    private final CaseAnswerMapper mapper;
    private final ObjectMapper json;

    public List<CaseQuestionVO> questions() {
        return mapper.questions();
    }

    public CaseTodayVO today(String user) {
        CaseTodayVO result = mapper.today(user);
        if (result == null) {
            CaseTodayVO empty = new CaseTodayVO();
            empty.setAnswerCount(0);
            empty.setQuestionCount(0);
            empty.setSectionCount(0);
            empty.setDone(false);
            return empty;
        }
        return result;
    }

    /** 按自然日聚合的历史案例作答；没有记录时返回空列表，由前端决定怎么画。 */
    public List<CaseTodayVO> history(String user) {
        return mapper.history(user);
    }

    /** 提交一条作答；questionCode+sectionCode 定位题目，日期服务端生成，前端日期只留痕。 */
    public CaseTodayVO save(String user, SaveCaseAnswerRequest request) {
        if (request == null || request.getQuestionCode() == null || request.getQuestionCode().isBlank()
                || request.getSectionCode() == null || request.getSectionCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "缺少案例题目定位信息");
        }
        String text = request.getAnswerText() == null ? "" : request.getAnswerText();
        if (text.length() > MAX_ANSWER_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "作答内容过长");
        }
        if (request.getScore() != null && (request.getScore() < 0 || request.getScore() > 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "得分须在 0 到 100 之间");
        }
        Long questionId = mapper.findQuestionId(request.getQuestionCode().trim(), request.getSectionCode().trim());
        if (questionId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "案例题目不存在");
        }
        List<Integer> checked = request.getCheckedPoints() == null
                ? new ArrayList<>() : request.getCheckedPoints();
        String checkedJson;
        try {
            checkedJson = json.writeValueAsString(checked);
        } catch (JsonProcessingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "采分点数据格式错误");
        }
        int written = mapper.insertAnswer(user, questionId, text, request.getScore(), checkedJson,
                request.getClientDate());
        if (written != 1) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "作答保存失败，请重试");
        }
        return today(user);
    }
}

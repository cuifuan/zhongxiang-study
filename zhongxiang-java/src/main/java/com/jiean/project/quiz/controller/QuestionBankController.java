package com.jiean.project.quiz.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.jiean.project.common.exception.CheckException;
import com.jiean.project.common.result.ResultBean;
import com.jiean.project.common.util.UserContextHolder;
import com.jiean.project.quiz.dto.*;
import com.jiean.project.quiz.dto.QuizModels.*;
import com.jiean.project.quiz.service.QuestionBankService;
import com.jiean.project.quiz.service.QuizService;
import com.jiean.project.quiz.service.QuizStudyStatsService;
import com.jiean.project.quiz.vo.QuestionBankVO;
import com.jiean.project.quiz.vo.QuizStudyStatsVO;
import com.jiean.project.quiz.constant.QuizPermissions;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

/** 通用账号题库接口，题库及轮次均校验当前登录账号。 @author ekko */
@RestController
@RequestMapping("/api/quiz/banks")
@RequiredArgsConstructor
@SaCheckPermission(QuizPermissions.QUIZ_PRACTICE)
public class QuestionBankController {
    private static final ZoneId STUDY_ZONE = ZoneId.of("Asia/Shanghai");
    private final QuestionBankService banks;
    private final QuizService quiz;
    private final QuizStudyStatsService studyStats;

    private String owner() {
        return UserContextHolder.getUserId();
    }

    private void choice(long id) {
        if (!QuestionBankService.CHOICE.equals(banks.require(owner(), id).bankType())) {
            throw new CheckException("请选择选择题题库");
        }
    }

    @GetMapping
    public ResultBean<List<QuestionBankVO>> list() {
        return ResultBean.ok(banks.list(owner()));
    }

    @GetMapping("/stats")
    public ResultBean<QuizStudyStatsVO> stats() {
        return ResultBean.ok(studyStats.stats(owner()));
    }

    @GetMapping("/overview")
    public ResultBean<Workspace> overview() {
        var states =
                banks.list(owner()).stream()
                        .filter(b -> QuestionBankService.CHOICE.equals(b.bankType()))
                        .map(b -> quiz.workspace(owner(), b.id()))
                        .toList();
        var sessions =
                states.stream()
                        .flatMap(s -> s.sessions().stream())
                        .sorted(Comparator.comparing(Session::getId).reversed())
                        .toList();
        return ResultBean.ok(
                new Workspace(LocalDate.now(STUDY_ZONE), sessions, List.of(), !sessions.isEmpty()));
    }

    @PostMapping
    public ResultBean<QuestionBankVO> create(@RequestBody CreateQuestionBankRequest body) {
        return ResultBean.ok(banks.create(owner(), body.name()));
    }

    @GetMapping("/{bank}/questions")
    public ResultBean<QuestionPage> page(
            @PathVariable long bank,
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResultBean.ok(banks.page(owner(), bank, keyword, page, size));
    }

    @PostMapping("/{bank}/questions")
    public ResultBean<Long> createQuestion(
            @PathVariable long bank, @RequestBody SaveBankQuestionRequest body) {
        return ResultBean.ok(banks.save(owner(), bank, null, body));
    }

    @PostMapping("/{bank}/questions/{id}")
    public ResultBean<Long> save(
            @PathVariable long bank,
            @PathVariable long id,
            @RequestBody SaveBankQuestionRequest body) {
        return ResultBean.ok(banks.save(owner(), bank, id, body));
    }

    @GetMapping("/{bank}/practice/questions")
    public ResultBean<List<Question>> questions(@PathVariable long bank) {
        choice(bank);
        return ResultBean.ok(quiz.questions(bank));
    }

    @GetMapping("/{bank}/workspace")
    public ResultBean<Workspace> workspace(@PathVariable long bank) {
        choice(bank);
        return ResultBean.ok(quiz.workspace(owner(), bank));
    }

    @PostMapping("/{bank}/sessions")
    public ResultBean<Workspace> start(@PathVariable long bank, @RequestBody StartRequest body) {
        choice(bank);
        return ResultBean.ok(
                quiz.start(owner(), bank, new StartRequest(QuizService.DAILY_MODE, null), true));
    }

    @PostMapping("/{bank}/sessions/{id}/answers")
    public ResultBean<Workspace> answer(
            @PathVariable long bank, @PathVariable long id, @RequestBody AnswerRequest body) {
        choice(bank);
        return ResultBean.ok(quiz.answer(owner(), bank, id, body));
    }

    @PostMapping("/{bank}/sessions/{id}/cursor")
    public ResultBean<Workspace> cursor(
            @PathVariable long bank, @PathVariable long id, @RequestBody CursorRequest body) {
        choice(bank);
        return ResultBean.ok(quiz.cursor(owner(), bank, id, body));
    }

    @PostMapping("/{bank}/sessions/{id}/finish")
    public ResultBean<Workspace> finish(@PathVariable long bank, @PathVariable long id) {
        choice(bank);
        return ResultBean.ok(quiz.finish(owner(), bank, id));
    }
}

package com.jiean.project.quiz.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.jiean.project.common.result.ResultBean;
import com.jiean.project.common.util.UserContextHolder;
import com.jiean.project.quiz.dto.SaveCaseAnswerRequest;
import com.jiean.project.quiz.service.CaseAnswerService;
import com.jiean.project.quiz.vo.CaseQuestionVO;
import com.jiean.project.quiz.vo.CaseTodayVO;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 中项案例题接口：清单、提交作答、当日统计。
 *
 * <p>路径挂在中项题库下，复用 quiz:practice 权限。日期以服务端为准，前端无法伪造当日判定。
 *
 * @author ekko
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/quiz/zhongxiang/cases")
@SaCheckPermission("quiz:practice")
public class CaseAnswerController {
    private final CaseAnswerService service;

    @GetMapping("/questions")
    public ResultBean<List<CaseQuestionVO>> questions() {
        return ResultBean.ok(service.questions());
    }

    @GetMapping("/today")
    public ResultBean<CaseTodayVO> today() {
        return ResultBean.ok(service.today(UserContextHolder.getUserId()));
    }

    /** 按日期倒序返回历史案例作答，供任务记录页展示。 */
    @GetMapping("/history")
    public ResultBean<List<CaseTodayVO>> history() {
        return ResultBean.ok(service.history(UserContextHolder.getUserId()));
    }

    @PostMapping("/answers")
    public ResultBean<CaseTodayVO> save(@RequestBody SaveCaseAnswerRequest request) {
        return ResultBean.ok(service.save(UserContextHolder.getUserId(), request));
    }
}

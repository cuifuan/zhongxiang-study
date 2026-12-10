package com.jiean.project.quiz.controller;

import com.jiean.project.common.result.ResultBean;
import com.jiean.project.quiz.dto.CreateReviewAttemptRequest;
import com.jiean.project.quiz.dto.CreateReviewTaskRequest;
import com.jiean.project.quiz.security.AgentAccessGuard;
import com.jiean.project.quiz.service.QuizReviewService;
import com.jiean.project.quiz.vo.QuizReviewNextVO;
import com.jiean.project.quiz.vo.QuizReviewTaskVO;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * AI 复测接口：拉待复测队列、取下一轮起点、登记任务、写复测结果。
 *
 * <p>只允许本机回环调用，不走 Sa-Token 登录态；账号由配置固定，避免 AI 持有口令。
 *
 * @author ekko
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/agent/review")
public class AgentReviewController {
    private final QuizReviewService service;
    private final AgentAccessGuard guard;

    /** 复测数据归属的账号，与中项学习中心同一账号。 */
    @Value("${agent.review.user-id}")
    private String agentUserId;

    /** 待复测队列；onlyDue=true 时只返回到期任务。 */
    @GetMapping("/due")
    public ResultBean<List<QuizReviewTaskVO>> due(
            HttpServletRequest request,
            @RequestParam(defaultValue = "false") boolean onlyDue) {
        guard.check(request);
        return ResultBean.ok(service.due(agentUserId, onlyDue));
    }

    /** 下一轮起点：最近一次复测的接续说明，加上最早到期的几条任务。 */
    @GetMapping("/next")
    public ResultBean<QuizReviewNextVO> next(HttpServletRequest request) {
        guard.check(request);
        return ResultBean.ok(service.next(agentUserId));
    }

    /** 登记一条新的待复测任务。 */
    @PostMapping("/tasks")
    public ResultBean<QuizReviewTaskVO> createTask(
            HttpServletRequest request, @RequestBody CreateReviewTaskRequest body) {
        guard.check(request);
        return ResultBean.ok(service.createTask(agentUserId, body));
    }

    /** 写一次复测结果；跨日独立答对才移出队列。 */
    @PostMapping("/tasks/{taskId}/attempts")
    public ResultBean<QuizReviewTaskVO> recordAttempt(
            HttpServletRequest request,
            @PathVariable long taskId,
            @RequestBody CreateReviewAttemptRequest body) {
        guard.check(request);
        return ResultBean.ok(service.recordAttempt(agentUserId, taskId, body));
    }
}

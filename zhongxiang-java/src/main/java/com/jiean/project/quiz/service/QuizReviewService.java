package com.jiean.project.quiz.service;

import com.jiean.project.common.util.IsoTime;
import com.jiean.project.quiz.constant.ReviewConstants;
import com.jiean.project.quiz.dto.CreateReviewAttemptRequest;
import com.jiean.project.quiz.dto.CreateReviewTaskRequest;
import com.jiean.project.quiz.entity.QuizReviewAttempt;
import com.jiean.project.quiz.entity.QuizReviewTask;
import com.jiean.project.quiz.mapper.QuizReviewMapper;
import com.jiean.project.quiz.vo.QuizReviewNextVO;
import com.jiean.project.quiz.vo.QuizReviewTaskVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 复测队列：对待复测任务出题、记录判定、按结果排下一次。
 *
 * <p>判定口径与错题本一致：提示后答对不算掌握，跨日独立答对才移出队列。
 *
 * @author ekko
 */
@Service
@RequiredArgsConstructor
public class QuizReviewService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final int NEXT_TASK_LIMIT = 3;

    private final QuizReviewMapper mapper;

    /** 待复测队列；onlyDue 为 true 时只返回到期任务。 */
    public List<QuizReviewTaskVO> due(String user, boolean onlyDue) {
        return mapper.due(user, onlyDue, ReviewConstants.DUE_DEFAULT_LIMIT);
    }

    /** 下一轮起点：最近一次复测的接续说明，加上最早到期的几条任务。 */
    public QuizReviewNextVO next(String user) {
        QuizReviewNextVO vo = new QuizReviewNextVO();
        vo.setNextStart(mapper.latestNextStart(user));
        vo.setTasks(mapper.due(user, false, NEXT_TASK_LIMIT));
        return vo;
    }

    /** 新建一条待复测任务；题目可以没有 Q 题号，用于口述复测项。 */
    @Transactional
    public QuizReviewTaskVO createTask(String user, CreateReviewTaskRequest request) {
        String title = normalizeTitle(request.getTitle());
        QuizReviewTask task = new QuizReviewTask();
        task.setUserId(user);
        task.setBankId(request.getBankId());
        task.setQuestionId(request.getQuestionId());
        task.setTitle(title);
        task.setCategory(truncate(request.getCategory()));
        task.setSubcategory(truncate(request.getSubcategory()));
        task.setCriterion(truncate(request.getCriterion()));
        task.setContext(truncate(request.getContext()));
        task.setStatus(ReviewConstants.STATUS_PENDING);
        task.setReviewCount(0);
        task.setDueDate(request.getDueDate());
        task.setSourceRef(truncate(request.getSourceRef()));
        mapper.insertTask(task);
        return mapper.task(user, task.getId());
    }

    /**
     * 记录一次复测并刷新排期。
     *
     * <p>跨日且独立答对才置为已掌握；其余情况保持待复测，按第几次复测取间隔天数。
     */
    @Transactional
    public QuizReviewTaskVO recordAttempt(
            String user, long taskId, CreateReviewAttemptRequest request) {
        String verdict = normalizeVerdict(request.getVerdict());
        QuizReviewTaskVO current = mapper.task(user, taskId);
        if (current == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "复测任务不存在");
        }
        OffsetDateTime now = OffsetDateTime.now(ZONE);
        boolean crossDay = Boolean.TRUE.equals(request.getCrossDay());
        String criterion = truncate(request.getCriterion());
        String context = truncate(request.getContext());

        QuizReviewAttempt attempt = new QuizReviewAttempt();
        attempt.setTaskId(taskId);
        attempt.setUserId(user);
        attempt.setVerdict(verdict);
        attempt.setCrossDay(crossDay);
        attempt.setContext(context);
        attempt.setAnswer(truncate(request.getAnswer()));
        attempt.setCriterion(criterion);
        attempt.setNote(truncate(request.getNote()));
        attempt.setNextStart(truncate(request.getNextStart()));
        attempt.setAttemptedAt(IsoTime.utc(now));
        mapper.insertAttempt(attempt);

        QuizReviewTask task = new QuizReviewTask();
        task.setId(taskId);
        task.setUserId(user);
        task.setReviewCount(current.getReviewCount() + 1);
        task.setLastVerdict(verdict);
        task.setCrossDay(crossDay);
        task.setLastAttemptAt(IsoTime.utc(now));
        task.setCriterion(criterion);
        task.setContext(context);
        if (ReviewConstants.VERDICT_INDEPENDENT.equals(verdict) && crossDay) {
            task.setStatus(ReviewConstants.STATUS_PASSED);
            task.setDueDate(null);
            task.setNextReviewAt(null);
        } else {
            LocalDate due = nextDueDate(now.toLocalDate(), task.getReviewCount());
            task.setStatus(ReviewConstants.STATUS_PENDING);
            task.setDueDate(due);
            task.setNextReviewAt(IsoTime.utc(due.atStartOfDay(ZONE).toOffsetDateTime()));
        }
        mapper.updateAfterAttempt(task);
        return mapper.task(user, taskId);
    }

    /** 按第几次复测在间隔表里取天数，超出最后一档后固定最后一档。 */
    private LocalDate nextDueDate(LocalDate today, int reviewCount) {
        List<Integer> intervals = ReviewConstants.REVIEW_INTERVAL_DAYS;
        int index = Math.min(reviewCount, intervals.size()) - 1;
        return today.plusDays(intervals.get(Math.max(index, 0)));
    }

    /** 标题必填，去掉首尾空白并限制长度。 */
    private String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "复测任务名称不能为空");
        }
        String trimmed = title.trim();
        if (trimmed.length() > ReviewConstants.TITLE_MAX_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "复测任务名称不要超过 " + ReviewConstants.TITLE_MAX_LENGTH + " 字");
        }
        return trimmed;
    }

    /** 判定只能是三种之一。 */
    private String normalizeVerdict(String verdict) {
        if (verdict == null || !ReviewConstants.VERDICTS.contains(verdict)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "判定只能是 independent、hinted 或 wrong");
        }
        return verdict;
    }

    /** 长文本统一裁到上限，避免一条记录撑爆列表。 */
    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() <= ReviewConstants.TEXT_MAX_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, ReviewConstants.TEXT_MAX_LENGTH);
    }
}

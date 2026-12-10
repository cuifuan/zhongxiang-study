package com.jiean.project.quiz.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiean.project.common.util.IsoTime;
import com.jiean.project.quiz.constant.MnemonicConstants;
import com.jiean.project.quiz.dto.RateMnemonicRequest;
import com.jiean.project.quiz.dto.UpdateMnemonicAnswerRequest;
import com.jiean.project.quiz.entity.QuizMnemonic;
import com.jiean.project.quiz.entity.QuizMnemonicProgress;
import com.jiean.project.quiz.mapper.QuizMnemonicMapper;
import com.jiean.project.quiz.vo.QuizMnemonicVO;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 助记词训练：读条目、合并账号进度、按自评结果排下一次复习。
 *
 * @author ekko
 */
@Service
@RequiredArgsConstructor
public class QuizMnemonicService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final String TERMS_FORMAT_MESSAGE = "助记词要点不是合法的 JSON 数组";

    private final QuizMnemonicMapper mapper;
    private final ObjectMapper objectMapper;

    /** 全部可训练条目，附带当前账号的掌握状态。 */
    public List<QuizMnemonicVO> list(String user) {
        List<QuizMnemonic> items = mapper.items(QuizService.ZHONGXIANG_BANK_CODE);
        Map<Long, QuizMnemonicProgress> byItem =
                mapper.progress(user).stream()
                        .collect(
                                Collectors.toMap(
                                        QuizMnemonicProgress::getMnemonicId, Function.identity()));
        return items.stream().map(item -> toVO(item, byItem.get(item.getId()))).toList();
    }

    /**
     * 记录一次自评。
     *
     * <p>掌握不再排期；模糊与不会按第几次评价取间隔天数，不会额外累计错误次数。
     */
    @Transactional
    public QuizMnemonicVO rate(String user, long id, RateMnemonicRequest request) {
        String status = request.getStatus();
        if (status == null || !MnemonicConstants.RATE_STATUSES.contains(status)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "自评结果只能是 known、fuzzy 或 unknown");
        }
        QuizMnemonic item = mapper.item(id, QuizService.ZHONGXIANG_BANK_CODE);
        if (item == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "助记词不存在或已下架");
        }
        QuizMnemonicProgress existing = mapper.progressOf(user, id);
        int reviewCount = existing == null ? 0 : existing.getReviewCount();
        int wrongCount = existing == null ? 0 : existing.getWrongCount();
        int nextReviewCount = reviewCount + 1;
        OffsetDateTime ratedAt = OffsetDateTime.now(ZONE);

        QuizMnemonicProgress saved = new QuizMnemonicProgress();
        saved.setUserId(user);
        saved.setMnemonicId(id);
        saved.setStatus(status);
        saved.setReviewCount(nextReviewCount);
        saved.setWrongCount(
                MnemonicConstants.STATUS_UNKNOWN.equals(status) ? wrongCount + 1 : wrongCount);
        saved.setLastRatedAt(IsoTime.utc(ratedAt));
        saved.setNextReviewAt(IsoTime.utc(nextReviewAt(status, nextReviewCount, ratedAt)));
        mapper.upsert(saved);
        return toVO(item, saved);
    }

    /** 清空当前账号的全部助记词进度，返回删除行数。 */
    @Transactional
    public int reset(String user) {
        return mapper.reset(user);
    }

    /**
     * 改写条目的标准答案：助记与要点。
     *
     * <p>关键词是考点本身，不在这里改；要点至少保留一条，空白行直接丢掉。
     */
    @Transactional
    public QuizMnemonicVO updateAnswer(String user, long id, UpdateMnemonicAnswerRequest request) {
        List<String> terms = normalizeTerms(request.getTerms());
        String mnemonic = normalizeMnemonic(request.getMnemonic());
        int changed =
                mapper.updateAnswer(
                        id, QuizService.ZHONGXIANG_BANK_CODE, mnemonic, toTermsJson(terms));
        if (changed == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "助记词不存在或已下架");
        }
        return toVO(
                mapper.item(id, QuizService.ZHONGXIANG_BANK_CODE), mapper.progressOf(user, id));
    }

    /** 去掉空行与首尾空格，逐条校验长度；一条不剩就拒绝保存。 */
    private List<String> normalizeTerms(List<String> terms) {
        List<String> cleaned = new ArrayList<>();
        if (terms != null) {
            for (String term : terms) {
                if (term == null) {
                    continue;
                }
                String trimmed = term.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (trimmed.length() > MnemonicConstants.TERM_MAX_LENGTH) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "单条要点不要超过 " + MnemonicConstants.TERM_MAX_LENGTH + " 字");
                }
                cleaned.add(trimmed);
            }
        }
        if (cleaned.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "答案要点至少保留一条");
        }
        return cleaned;
    }

    /** 助记可以留空；空白一律存 NULL，和前 100 条的取值口径一致。 */
    private String normalizeMnemonic(String mnemonic) {
        if (mnemonic == null) {
            return null;
        }
        String trimmed = mnemonic.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MnemonicConstants.MNEMONIC_MAX_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "助记不要超过 " + MnemonicConstants.MNEMONIC_MAX_LENGTH + " 字");
        }
        return trimmed;
    }

    /** 要点在库里存 JSON 数组文本，读回时由 parseTerms 解析。 */
    private String toTermsJson(List<String> terms) {
        try {
            return objectMapper.writeValueAsString(terms);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(TERMS_FORMAT_MESSAGE, e);
        }
    }

    /** 掌握状态不再排期；其余状态按第几次评价在间隔表里取值。 */
    private OffsetDateTime nextReviewAt(String status, int reviewCount, OffsetDateTime ratedAt) {
        if (MnemonicConstants.STATUS_KNOWN.equals(status)) {
            return null;
        }
        List<Integer> intervals = MnemonicConstants.REVIEW_INTERVAL_DAYS;
        int index = Math.min(reviewCount, intervals.size()) - 1;
        return ratedAt.plusDays(intervals.get(Math.max(index, 0)));
    }

    private QuizMnemonicVO toVO(QuizMnemonic item, QuizMnemonicProgress progress) {
        QuizMnemonicVO vo = new QuizMnemonicVO();
        vo.setId(item.getId());
        vo.setSeq(item.getSeq());
        vo.setCategory(item.getCategory());
        vo.setKeyword(item.getKeyword());
        vo.setMnemonic(item.getMnemonic());
        vo.setTerms(parseTerms(item.getTerms()));
        vo.setPitfalls(item.getPitfalls());
        vo.setExamWeight(item.getExamWeight());
        vo.setWrongCount(progress == null ? 0 : progress.getWrongCount());
        vo.setReviewCount(progress == null ? 0 : progress.getReviewCount());
        if (progress != null) {
            vo.setStatus(progress.getStatus());
            vo.setLastRatedAt(progress.getLastRatedAt());
            vo.setNextReviewAt(progress.getNextReviewAt());
        }
        return vo;
    }

    private List<String> parseTerms(String terms) {
        try {
            return objectMapper.readValue(terms, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(TERMS_FORMAT_MESSAGE, e);
        }
    }
}

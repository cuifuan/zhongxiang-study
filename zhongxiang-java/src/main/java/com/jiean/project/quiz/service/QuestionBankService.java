package com.jiean.project.quiz.service;

import com.jiean.project.common.exception.CheckException;
import com.jiean.project.quiz.dto.QuizModels.QuestionPage;
import com.jiean.project.quiz.dto.SaveBankQuestionRequest;
import com.jiean.project.quiz.mapper.QuestionBankMapper;
import com.jiean.project.quiz.mapper.QuizMapper;
import com.jiean.project.quiz.vo.QuestionBankVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** 账号题库归属、题目维护和选择题校验。 @author ekko */
@Service
@RequiredArgsConstructor
public class QuestionBankService {
    public static final String CHOICE = "choice", VOCABULARY = "vocabulary";
    private static final int NAME_LIMIT = 100,
            STEM_LIMIT = 20000,
            OPTION_LIMIT = 5000,
            CATEGORY_LIMIT = 100,
            EXPLANATION_LIMIT = 50000,
            PAGE_SIZE_MAX = 100,
            PAGE_MAX = 10000,
            PAGE_MIN = 1;
    private static final List<String> KEYS = List.of("A", "B", "C", "D");
    private final QuestionBankMapper banks;
    private final QuizMapper questions;

    public List<QuestionBankVO> list(String owner) {
        return banks.list(owner);
    }

    public QuestionBankVO require(String owner, long bank) {
        return list(owner).stream()
                .filter(b -> b.id() == bank)
                .findFirst()
                .orElseThrow(() -> new CheckException("题库不存在或不属于当前账号"));
    }

    public long requireVocabulary(String owner) {
        return list(owner).stream()
                .filter(bank -> VOCABULARY.equals(bank.bankType()))
                .findFirst()
                .orElseThrow(() -> new CheckException("单词题库不属于当前账号"))
                .id();
    }

    /**
     * 校验中项题库归属并返回题库主键。
     *
     * @author ekko
     */
    public long requireZhongxiang(String owner) {
        Long bank = questions.bankIdByCode(QuizService.ZHONGXIANG_BANK_CODE);
        if (bank == null) {
            throw new CheckException("中项题库不存在");
        }
        require(owner, bank);
        return bank;
    }

    public void requireQuestion(String owner, long question) {
        Long bank = banks.bankForQuestion(question);
        if (bank == null) {
            throw new CheckException("题目不存在");
        }
        require(owner, bank);
    }

    @Transactional
    public QuestionBankVO create(String owner, String name) {
        return banks.create(owner, "personal-" + UUID.randomUUID(), text(name, NAME_LIMIT, "题库名称"));
    }

    @Transactional(readOnly = true)
    public QuestionPage page(String owner, long bank, String keyword, int page, int size) {
        require(owner, bank);
        int safePage = Math.min(Math.max(page, PAGE_MIN), PAGE_MAX),
                safeSize = Math.min(Math.max(size, PAGE_MIN), PAGE_SIZE_MAX);
        String key = keyword == null || keyword.isBlank() ? null : keyword.trim();
        var records =
                questions.adminQuestions(
                        bank, key, null, safeSize, (safePage - PAGE_MIN) * safeSize);
        if (!records.isEmpty()) {
            var options = questions.optionsByIds(records.stream().map(q -> q.getId()).toList());
            records.forEach(
                    q ->
                            q.setOptions(
                                    options.stream()
                                            .filter(o -> o.getQuestionId().equals(q.getId()))
                                            .toList()));
        }
        return new QuestionPage(
                records, questions.adminQuestionCount(bank, key, null), safePage, safeSize);
    }

    @Transactional
    public long save(String owner, long bank, Long id, SaveBankQuestionRequest body) {
        if (!CHOICE.equals(require(owner, bank).bankType())) {
            throw new CheckException("请使用单词维护入口");
        }
        if (id != null
                && body != null
                && body.stem() == null
                && body.options() == null
                && body.correctOption() == null) {
            String category = text(body.category(), CATEGORY_LIMIT, "分类");
            String explanation = optional(body.explanation(), EXPLANATION_LIMIT, "解析");
            questions.lockUser(owner);
            if (banks.updateCategoryAndExplanation(bank, id, category, explanation) != 1) {
                throw new CheckException("题目不属于当前题库");
            }
            return id;
        }
        if (body == null
                || body.options() == null
                || body.options().size() != KEYS.size()
                || !KEYS.contains(body.correctOption())) {
            throw new CheckException("请填写四个选项并选择一个正确答案");
        }
        var clean =
                new SaveBankQuestionRequest(
                        text(body.stem(), STEM_LIMIT, "题干"),
                        text(body.category(), CATEGORY_LIMIT, "分类"),
                        optional(body.explanation(), EXPLANATION_LIMIT, "解析"),
                        body.options().stream().map(s -> text(s, OPTION_LIMIT, "选项")).toList(),
                        body.correctOption());
        questions.lockUser(owner);
        long question;
        boolean optionsChanged = true;
        if (id == null) {
            String uuid = UUID.randomUUID().toString();
            question = banks.insert(bank, uuid, "Q-" + uuid, clean);
        } else {
            var existing = questions.adminQuestion(id, bank);
            if (existing == null) {
                throw new CheckException("题目不属于当前题库");
            }
            var oldOptions = questions.optionsByIds(List.of(id));
            optionsChanged =
                    !oldOptions.stream().map(o -> o.getContent()).toList().equals(clean.options())
                            || !oldOptions.stream()
                                    .filter(o -> o.getIsCorrect())
                                    .map(o -> o.getOptionKey())
                                    .toList()
                                    .equals(List.of(clean.correctOption()));
            if (banks.hasPractice(id)
                    && (!existing.getStem().equals(clean.stem()) || optionsChanged)) {
                throw new CheckException("题目已有练习记录，仅可修改分类和解析；需要调整题干或答案时请新增题目");
            }
            if (banks.update(bank, id, clean) != 1) {
                throw new CheckException("题目不属于当前题库");
            }
            question = id;
        }
        if (optionsChanged) {
            banks.options(question, clean.options(), clean.correctOption());
        }
        return question;
    }

    private String text(String value, int limit, String field) {
        if (value == null || value.isBlank()) {
            throw new CheckException("请填写" + field);
        }
        return optional(value, limit, field);
    }

    private String optional(String value, int limit, String field) {
        String clean = value == null ? "" : value.trim();
        if (clean.length() > limit) {
            throw new CheckException(field + "过长");
        }
        return clean;
    }
}

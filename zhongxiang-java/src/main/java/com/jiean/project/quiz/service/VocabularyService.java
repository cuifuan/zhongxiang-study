package com.jiean.project.quiz.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiean.project.common.exception.CheckException;
import com.jiean.project.common.util.IsoTime;
import com.jiean.project.quiz.dto.*;
import com.jiean.project.quiz.entity.VocabularyAttempt;
import com.jiean.project.quiz.enums.VocabularyDirection;
import com.jiean.project.quiz.mapper.VocabularyMapper;
import com.jiean.project.quiz.vo.*;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

/** 按系统账号进行双向单词选择题、判分和间隔复习，答案由服务端快照确定。 @author ekko */
@Service
@RequiredArgsConstructor
public class VocabularyService {
    private static final int OPTION_COUNT = 4;
    private static final int EXPLANATION_LIMIT = 50000;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_IMPORT_WORDS = 300;
    private static final int MAX_IMPORT_CHARACTERS = 60000;
    private static final int ENGLISH_LIMIT = 80;
    private static final int MEANING_LIMIT = 160;
    private static final int CATEGORY_LIMIT = 40;
    private static final List<String> OPTION_KEYS = List.of("A", "B", "C", "D");
    private final VocabularyMapper mapper;
    private final QuestionBankService banks;
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public VocabularyWorkspaceVO workspace(String owner, VocabularyDirection direction) {
        requireDirection(direction);
        long bank = banks.requireVocabulary(owner);
        return mapper.workspace(
                bank,
                owner,
                direction,
                IsoTime.now(),
                question(mapper.open(bank, owner, direction)));
    }

    @Transactional
    public VocabularyWorkspaceVO next(String owner, VocabularyDirection direction) {
        requireDirection(direction);
        long bank = banks.requireVocabulary(owner);
        mapper.lockOwner(owner);
        var pending = mapper.open(bank, owner, direction);
        if (pending == null) {
            Long wordId =
                    mapper.nextWord(bank, owner, direction, IsoTime.now());
            if (wordId != null) {
                var target = mapper.word(bank, wordId);
                var pool = new ArrayList<>(mapper.words(bank));
                Collections.shuffle(pool);
                // 优先同一分类，排除相同提示／同义答案，保证四个选项只有一个可判定答案。
                pool.sort(Comparator.comparing(word -> !word.category().equals(target.category())));
                var candidates = new ArrayList<String>();
                candidates.add(option(target, direction));
                for (var word : pool) {
                    if (!word.meaning().equals(target.meaning())
                            && !word.english().equalsIgnoreCase(target.english())
                            && !candidates.contains(option(word, direction))) {
                        candidates.add(option(word, direction));
                        if (candidates.size() == OPTION_COUNT) {
                            break;
                        }
                    }
                }
                if (candidates.size() < OPTION_COUNT) {
                    throw new CheckException("至少需要4个不同英文和中文含义的启用单词才能训练，请先补充词库");
                }
                Collections.shuffle(candidates);
                var options = new ArrayList<VocabularyOptionVO>();
                for (int i = 0; i < candidates.size(); i++) {
                    options.add(new VocabularyOptionVO(OPTION_KEYS.get(i), candidates.get(i)));
                }
                String correct = OPTION_KEYS.get(candidates.indexOf(option(target, direction)));
                mapper.createAttempt(
                        bank, UUID.randomUUID(), owner, target, direction, write(options), correct);
                pending = mapper.open(bank, owner, direction);
            }
        }
        return mapper.workspace(
                bank, owner, direction, IsoTime.now(), question(pending));
    }

    @Transactional
    public VocabularyAnswerVO answer(
            String owner, UUID attemptId, VocabularyAnswerRequest request) {
        if (request == null || !OPTION_KEYS.contains(request.optionKey())) {
            throw new CheckException("请选择A、B、C或D");
        }
        long bank = banks.requireVocabulary(owner);
        mapper.lockOwner(owner);
        var attempt = mapper.attempt(bank, owner, attemptId);
        if (attempt == null) {
            throw new CheckException("题目不存在或不属于当前账号");
        }
        if (attempt.cancelled()) {
            throw new CheckException("词条已调整，请重新开始下一题");
        }
        if (attempt.selectedOption() != null) {
            if (!attempt.selectedOption().equals(request.optionKey())) {
                throw new CheckException("这道题已经提交，请进入下一题");
            }
            return result(attempt);
        }
        var word = mapper.word(bank, attempt.wordId());
        if (word == null || !word.enabled()) {
            throw new CheckException("词条已停用，请重新开始下一题");
        }
        boolean correct = attempt.correctOption().equals(request.optionKey());
        int stage =
                VocabularySchedule.stage(
                        mapper.previousStage(owner, attempt.wordId(), attempt.direction()),
                        correct);
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        mapper.answer(
                attempt,
                request.optionKey(),
                stage,
                IsoTime.utc(now),
                IsoTime.utc(VocabularySchedule.next(stage, now)),
                correct);
        return result(mapper.attempt(bank, owner, attemptId));
    }

    @Transactional(
            readOnly = true,
            isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public VocabularyWordPageVO page(String owner, String keyword, int page, int size) {
        long bank = banks.requireVocabulary(owner);
        String text = keyword == null ? "" : keyword.trim();
        if (text.length() > MEANING_LIMIT || size < 1 || size > MAX_PAGE_SIZE || page < 1) {
            throw new CheckException("分页或关键词参数不正确");
        }
        long total = mapper.count(bank, text);
        int current = (int) Math.min(page, Math.max(1, (total + size - 1) / size));
        return new VocabularyWordPageVO(
                mapper.page(bank, text, size, (current - 1) * size), total, current, size);
    }

    @Transactional
    public VocabularyWordVO save(String owner, Long id, VocabularyWordRequest request) {
        long bank = banks.requireVocabulary(owner);
        var valid = validate(request);
        try {
            if (id == null) {
                var created =
                        mapper.insert(
                                bank,
                                valid.english(),
                                valid.meaning(),
                                valid.category(),
                                valid.enabled());
                mapper.explanation(created.id(), valid.explanation());
                return mapper.word(bank, created.id());
            }
            var old = mapper.word(bank, id);
            if (old == null) {
                throw new CheckException("单词不存在");
            }
            boolean changed =
                    !old.english().equals(valid.english())
                            || !old.meaning().equals(valid.meaning());
            mapper.update(
                    id,
                    valid.english(),
                    valid.meaning(),
                    valid.category(),
                    valid.enabled(),
                    changed);
            mapper.explanation(id, valid.explanation());
            return mapper.word(bank, id);
        } catch (DuplicateKeyException error) {
            throw new CheckException("该英文已存在，请编辑现有词条");
        }
    }

    @Transactional
    public VocabularyImportVO importWords(String owner, VocabularyImportRequest request) {
        long bank = banks.requireVocabulary(owner);
        if (request == null
                || request.text() == null
                || request.text().isBlank()
                || request.text().length() > MAX_IMPORT_CHARACTERS) {
            throw new CheckException("请粘贴单词，每次最多300行");
        }
        var rows = new ArrayList<VocabularyWordRequest>();
        for (String line : request.text().split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            var cells = line.split("\t", -1);
            if (cells.length < 2 || cells.length > 3) {
                throw new CheckException("每行须为：英文、中文、可选分类，以Tab分隔；本次未导入");
            }
            rows.add(
                    validate(
                            new VocabularyWordRequest(
                                    cells[0],
                                    cells[1],
                                    cells.length == 3 ? cells[2] : "课本单词",
                                    true)));
        }
        if (rows.isEmpty() || rows.size() > MAX_IMPORT_WORDS) {
            throw new CheckException("每次导入1至300个单词");
        }
        int inserted = 0;
        for (var row : rows) {
            if (mapper.insertIfAbsent(bank, row.english(), row.meaning(), row.category())) {
                inserted++;
            }
        }
        return new VocabularyImportVO(inserted, rows.size() - inserted);
    }

    private VocabularyWordRequest validate(VocabularyWordRequest request) {
        if (request == null
                || request.english() == null
                || request.meaning() == null
                || request.category() == null) {
            throw new CheckException("英文、中文和分类不能为空");
        }
        String english = request.english().trim().toLowerCase(Locale.ROOT);
        String meaning = request.meaning().trim();
        String category = request.category().trim();
        if (english.isEmpty()
                || english.length() > ENGLISH_LIMIT
                || !english.matches("[a-z][a-z '-]*")
                || meaning.isEmpty()
                || meaning.length() > MEANING_LIMIT
                || category.isEmpty()
                || category.length() > CATEGORY_LIMIT
                || meaning.contains("\n")
                || category.contains("\n")) {
            throw new CheckException("请检查词条：英文最多80字，中文最多160字，分类最多40字，内容不可为空或换行");
        }
        String explanation = request.explanation() == null ? "" : request.explanation().trim();
        if (explanation.length() > EXPLANATION_LIMIT) {
            throw new CheckException("解析过长");
        }
        return new VocabularyWordRequest(
                english,
                meaning,
                category,
                request.enabled() == null || request.enabled(),
                explanation);
    }

    private void requireDirection(VocabularyDirection direction) {
        if (direction == null) {
            throw new CheckException("请选择汉译英或英译汉");
        }
    }

    private String option(VocabularyWordVO word, VocabularyDirection direction) {
        return direction == VocabularyDirection.CN_EN ? word.english() : word.meaning();
    }

    private VocabularyQuestionVO question(VocabularyAttempt attempt) {
        if (attempt == null) {
            return null;
        }
        try {
            var options =
                    json.readValue(
                            attempt.optionsJson(),
                            new TypeReference<List<VocabularyOptionVO>>() {});
            return new VocabularyQuestionVO(
                    attempt.id(),
                    attempt.direction(),
                    attempt.direction() == VocabularyDirection.CN_EN
                            ? attempt.meaning()
                            : attempt.english(),
                    attempt.category(),
                    options);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("单词题目格式异常", error);
        }
    }

    private VocabularyAnswerVO result(VocabularyAttempt attempt) {
        return new VocabularyAnswerVO(
                attempt.id(),
                attempt.selectedOption(),
                attempt.correctOption(),
                attempt.correctOption().equals(attempt.selectedOption()),
                attempt.english(),
                attempt.meaning(),
                attempt.stage(),
                attempt.nextReviewAt(),
                mapper.explanation(attempt.wordId()));
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("单词选项不能保存", error);
        }
    }
}

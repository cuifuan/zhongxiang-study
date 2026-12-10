package com.jiean.project.quiz.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.jiean.project.quiz.dto.QuizModels.*;
import com.jiean.project.quiz.mapper.QuizMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 处理抽题、判题、进度和旧记录导入。
 *
 * @author ekko
 */
@Service
@RequiredArgsConstructor
public class QuizService {
    public static final String DAILY_MODE = "daily";
    private static final String QUICK_MODE = "quick";
    private static final String ACTIVE_STATUS = "active";
    private static final String FINISHED_STATUS = "finished";
    private static final String WRONG_MODE = "wrong";
    private static final String OTHER_STUDY_MODULE = "标准规范及其他";
    private static final int WRONG_REVIEW_DAYS = 2;
    private static final String CHAPTER_MODE = "chapter";
    private static final String SECTION_MODE = "section";
    private static final String CHAPTER_TEST_MODE = "chapter_test";
    private static final String MODULE_TEST_MODE = "module_test";
    private static final String MOCK_MODE = "mock";
    private static final String CHAPTER_WRONG_MODE = "chapter_wrong";
    private static final String SECTION_SEPARATOR = "｜";
    private static final int STUDY_ROUND_SIZE = 20;
    /** 错题重练：从错题本随机抽 10 道，与每日队列的错题复测段保持一致。 */
    private static final int WRONG_ROUND_SIZE = 10;
    /** 每日队列构成：10 道错题复测 + 10 道新题。 */
    private static final int DAILY_RETEST_SIZE = 10;
    private static final int DAILY_NEW_SIZE = 10;
    private static final int MODULE_TEST_SIZE = 30;
    private static final int MOCK_SIZE = 75;
    private static final int CURRENT_TEXTBOOK = 4;
    private static final Set<String> STUDY_MODES =
            Set.of(
                    CHAPTER_MODE,
                    SECTION_MODE,
                    CHAPTER_TEST_MODE,
                    MODULE_TEST_MODE,
                    MOCK_MODE,
                    CHAPTER_WRONG_MODE);
    private static final Map<String, Set<String>> STUDY_MODULES =
            Map.of(
                    "技术",
                    Set.of("信息化与信息技术", "信息系统治理与管理", "信息系统工程"),
                    "项目管理上",
                    Set.of("项目管理概论", "立项管理", "整合管理", "范围管理", "进度管理", "成本管理", "质量管理"),
                    "项目管理下",
                    Set.of("资源管理", "沟通管理", "风险管理", "采购管理", "干系人管理"),
                    "高级项目管理",
                    Set.of("项目绩效域", "配置与变更管理", "项目管理科学基础"),
                    OTHER_STUDY_MODULE,
                    Set.of("法律法规与标准", "专业英语", "未分类"));

    /**
     * 中项第 3 版领域分组。
     *
     * <p>分类名与题库的 level1 字段一致，不能与其他教材版本的章节表混用。
     *
     * @author ekko
     */
    private static final Map<String, Set<String>> ZHONGXIANG_MODULES =
            Map.of(
                    "技术",
                    Set.of("IT基础/信息化"),
                    "项目管理上",
                    Set.of("项目管理基础", "整体管理", "范围管理", "时间管理", "成本管理", "质量管理"),
                    "项目管理下",
                    Set.of("人力资源管理", "沟通管理", "风险管理", "采购管理", "干系人管理"),
                    OTHER_STUDY_MODULE,
                    Set.of("法律法规与标准", "专业英语", "未分类"));
    private final QuizMapper mapper;
    private final QuizFigureService figures;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /** 页码从 1 开始，同时用于把页码换算成 OFFSET。 */
    private static final int ADMIN_PAGE_MIN = 1;

    /** 页码上限，避免超大 OFFSET 溢出。 */
    private static final int ADMIN_PAGE_MAX = 10_000;

    private static final int ADMIN_PAGE_SIZE_DEFAULT = 20;
    private static final int ADMIN_PAGE_SIZE_MAX = 100;

    private LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static final String ZHONGXIANG_BANK_CODE = "ruankao-zhongxiang";

    private long bank(String code) {
        Long id = mapper.bankIdByCode(code);
        if (id == null) {
            throw error(HttpStatus.NOT_FOUND, "题库尚未导入：" + code);
        }
        return id;
    }

    /** 题库对应的教材版本；中项题库按第 3 版排序。 */
    private static int textbook(String code) {
        return ZHONGXIANG_BANK_CODE.equals(code) ? 3 : CURRENT_TEXTBOOK;
    }

    private static Map<String, Set<String>> modules(String code) {
        return ZHONGXIANG_BANK_CODE.equals(code) ? ZHONGXIANG_MODULES : STUDY_MODULES;
    }

    private void lock(String user) {
        if (mapper.lockUser(user) == null) {
            throw error(HttpStatus.UNAUTHORIZED, "账号不存在");
        }
    }

    static ResponseStatusException error(HttpStatus status, String text) {
        return new ResponseStatusException(status, text);
    }

    public List<Question> questions(long bank) {
        List<Question> questions = mapper.questions(bank);
        Map<Long, List<Option>> options =
                mapper.options(bank).stream().collect(Collectors.groupingBy(Option::getQuestionId));
        questions.forEach(q -> q.setOptions(options.getOrDefault(q.getId(), List.of())));
        var linkedFigures = figures.inBank(bank);
        questions.forEach(q -> q.setFigures(linkedFigures.getOrDefault(q.getId(), List.of())));
        return questions;
    }

    public QuestionPage adminQuestions(
            long bank, String keyword, String category, int page, int size) {
        int safePage = Math.min(Math.max(page, ADMIN_PAGE_MIN), ADMIN_PAGE_MAX);
        int safeSize =
                size < ADMIN_PAGE_MIN
                        ? ADMIN_PAGE_SIZE_DEFAULT
                        : Math.min(size, ADMIN_PAGE_SIZE_MAX);
        String key = blankToNull(keyword);
        String cat = blankToNull(category);
        long total = mapper.adminQuestionCount(bank, key, cat);
        List<Question> records = List.of();
        if (total > 0) {
            records =
                    mapper.adminQuestions(
                            bank, key, cat, safeSize, (safePage - ADMIN_PAGE_MIN) * safeSize);
            attachOptions(records);
        }
        return new QuestionPage(records, total, safePage, safeSize);
    }

    @Transactional
    public Question updateExplanation(long bank, long id, String text) {
        String content = text == null ? "" : text.trim();
        if (mapper.updateExplanation(id, bank, content) == 0) {
            throw error(HttpStatus.NOT_FOUND, "题目不存在或已停用");
        }
        Question question = mapper.adminQuestion(id, bank);
        attachOptions(List.of(question));
        return question;
    }

    private void attachOptions(List<Question> questions) {
        List<Long> ids = questions.stream().map(Question::getId).toList();
        Map<Long, List<Option>> options =
                mapper.optionsByIds(ids).stream()
                        .collect(Collectors.groupingBy(Option::getQuestionId));
        questions.forEach(q -> q.setOptions(options.getOrDefault(q.getId(), List.of())));
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /**
     * 列出题库中可用的领域，供管理页筛选。
     *
     * @author ekko
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<String> adminCategories(long bank) {
        return mapper.categories(bank);
    }

    public Workspace workspace(String user, long bank) {
        List<Session> sessions = mapper.sessions(user, bank);
        Map<Long, List<Item>> items =
                mapper.items(user, bank).stream()
                        .collect(Collectors.groupingBy(Item::getSessionId));
        sessions.forEach(s -> s.setItems(items.getOrDefault(s.getId(), List.of())));
        return new Workspace(
                today(), sessions, mapper.wrong(user, bank), mapper.dataCount(user, bank) > 0);
    }

    private Session own(String user, long bank, long session) {
        return workspace(user, bank).sessions().stream()
                .filter(s -> s.getId() == session)
                .findFirst()
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "练习不存在"));
    }

    /**
     * 按题库代码开始一轮练习。
     *
     * @author ekko
     */
    @Transactional
    public Workspace start(String user, String code, StartRequest request) {
        long bank = bank(code);
        int textbook = textbook(code);
        if (request != null && QUICK_MODE.equals(request.mode())) {
            return startQuickPractice(user, bank, textbook);
        }
        if (request != null && request.mode() != null && STUDY_MODES.contains(request.mode())) {
            return startStudyRound(user, bank, request, textbook, modules(code));
        }
        return start(user, bank, request, false, textbook);
    }

    public Workspace start(String user, long bank, StartRequest request, boolean restart) {
        return start(user, bank, request, restart, CURRENT_TEXTBOOK);
    }

    public Workspace start(
            String user, long bank, StartRequest request, boolean restart, int textbook) {
        lock(user);
        if (request == null
                || request.mode() == null
                || !Set.of(DAILY_MODE, "domain", "wrong").contains(request.mode())) {
            throw error(HttpStatus.BAD_REQUEST, "练习模式不正确");
        }
        Workspace state = workspace(user, bank);
        // 只复用今天尚未结束的每日练习；往日遗留的 active 若也参与判断，会永远开不出新一组。
        if (restart
                && state.sessions().stream()
                        .anyMatch(
                                s ->
                                        s.getStatus().equals(ACTIVE_STATUS)
                                                && s.getMode().equals(DAILY_MODE)
                                                && s.getPracticeDate().equals(today()))) {
            return state;
        }
        if (!restart
                && request.mode().equals(DAILY_MODE)
                && state.sessions().stream()
                        .anyMatch(
                                s ->
                                        s.getMode().equals(DAILY_MODE)
                                                && s.getPracticeDate().equals(today()))) {
            return state;
        }
        if (request.mode().equals(DAILY_MODE)) {
            mapper.abandonStaleDaily(user, bank, today());
        }
        List<Question> all = questions(bank);
        List<Question> pool;
        if (request.mode().equals("wrong")) {
            Set<String> ids =
                    state.wrong().stream().map(Wrong::getCode).collect(Collectors.toSet());
            pool = new ArrayList<>(all.stream().filter(q -> ids.contains(q.getCode())).toList());
        } else if (request.mode().equals("domain")) {
            if (request.category() == null || request.category().isBlank()) {
                throw error(HttpStatus.BAD_REQUEST, "请选择领域");
            }
            pool =
                    new ArrayList<>(
                            all.stream()
                                    .filter(
                                            q ->
                                                    q.getCategory().equals(request.category())
                                                            && Objects.equals(
                                                                    q.getTextbookEdition(), textbook))
                                    .toList());
            if (pool.size() < 5) {
                pool =
                        new ArrayList<>(
                                all.stream()
                                        .filter(q -> q.getCategory().equals(request.category()))
                                        .toList());
            }
        } else {
            pool = dailyPool(user, bank, all, textbook, state.wrong());
        }
        if (pool.isEmpty()) {
            throw error(HttpStatus.BAD_REQUEST, "没有可练习的题目");
        }
        if (!request.mode().equals(DAILY_MODE)) {
            Collections.shuffle(pool);
            mapper.abandonDomain(user, bank);
        }
        String title =
                switch (request.mode()) {
                    case DAILY_MODE -> "每日 20 题";
                    case "wrong" -> "错题重练";
                    default -> request.category();
                };
        // 错题轮次只出 10 道（pool 此前已打乱，取前 10 即随机 10 道）；其余模式仍为 20 道。
        int roundSize = WRONG_MODE.equals(request.mode()) ? WRONG_ROUND_SIZE : STUDY_ROUND_SIZE;
        create(
                user,
                bank,
                request.mode(),
                title,
                request.category(),
                today(),
                ACTIVE_STATUS,
                0,
                false,
                pool.subList(0, Math.min(roundSize, pool.size())),
                Map.of());
        return workspace(user, bank);
    }

    /**
     * 每日队列：先按错题复测（错得多的先，同样错次时久未复习的先），再补未答对过的新题，
     * 新题优先落在错题最集中的章节；不足 20 道时按题目编号兜底，全程不重复同一道题。
     *
     * @author ekko
     */
    private List<Question> dailyPool(
            String user, long bank, List<Question> all, int textbook, List<Wrong> wrongs) {
        Map<String, Question> byCode =
                all.stream()
                        .filter(q -> Objects.equals(q.getTextbookEdition(), textbook))
                        .collect(Collectors.toMap(Question::getCode, q -> q, (left, right) -> left));
        List<Question> pool = new ArrayList<>();
        Set<Long> picked = new HashSet<>();

        // 复测排序：错得多的优先，同样次数下拖得久的优先。
        List<Wrong> ordered = new ArrayList<>(wrongs);
        ordered.sort(
                Comparator.comparing(Wrong::getCount)
                        .reversed()
                        .thenComparing(
                                wrong -> wrong.getLast() == null ? LocalDate.MIN : wrong.getLast()));
        LocalDate day = today();
        for (Wrong wrong : ordered) {
            if (pool.size() >= DAILY_RETEST_SIZE) {
                break;
            }
            // 隔日复测：只挑「上次答错早于今天」的题。当天刚错的题不进本轮，
            // 留到第二天再考，否则随手刷刚错完、回到每日 20 题又撞见同一道。
            if (wrong.getLast() != null && !wrong.getLast().isBefore(day)) {
                continue;
            }
            Question question = byCode.get(wrong.getCode());
            if (question != null && picked.add(question.getId())) {
                pool.add(question);
            }
        }
        // 统一按字符串比较：MyBatis 返回的 id 可能是 Long／BigInteger，直接按对象比较会静默失配。
        Set<String> answered =
                mapper.answeredCorrectly(user, bank).stream()
                        .map(String::valueOf)
                        .collect(Collectors.toSet());
        Set<String> wrongCodes =
                ordered.stream().map(Wrong::getCode).collect(Collectors.toSet());
        Map<String, Long> wrongByCategory =
                ordered.stream()
                        .map(wrong -> byCode.get(wrong.getCode()))
                        .filter(Objects::nonNull)
                        .collect(Collectors.groupingBy(Question::getCategory, Collectors.counting()));
        List<Question> fresh =
                all.stream()
                        .filter(q -> Objects.equals(q.getTextbookEdition(), textbook))
                        .filter(q -> !answered.contains(String.valueOf(q.getId())))
                        .filter(q -> !wrongCodes.contains(q.getCode()))
                        .filter(q -> !picked.contains(q.getId()))
                        .sorted(
                                Comparator.comparingLong(
                                                (Question q) ->
                                                        wrongByCategory.getOrDefault(
                                                                q.getCategory(), 0L))
                                        .reversed()
                                        .thenComparing(Question::getId))
                        .toList();
        for (Question question : fresh) {
            if (pool.size() >= DAILY_RETEST_SIZE + DAILY_NEW_SIZE) {
                break;
            }
            if (picked.add(question.getId())) {
                pool.add(question);
            }
        }

        if (pool.size() < DAILY_RETEST_SIZE + DAILY_NEW_SIZE) {
            for (Question question : all) {
                if (pool.size() >= DAILY_RETEST_SIZE + DAILY_NEW_SIZE) {
                    break;
                }
                if (picked.add(question.getId())) {
                    pool.add(question);
                }
            }
        }
        return pool;
    }

    private Workspace startQuickPractice(String user, long bank, int textbook) {
        lock(user);
        Workspace state = workspace(user, bank);
        List<Question> pool = new ArrayList<>(questions(bank));
        if (pool.isEmpty()) {
            throw error(HttpStatus.BAD_REQUEST, "题库暂无可练习的题目");
        }
        Set<Long> available = pool.stream().map(Question::getId).collect(Collectors.toSet());
        for (Session round : state.sessions()) {
            if (!QUICK_MODE.equals(round.getMode()) || !ACTIVE_STATUS.equals(round.getStatus())) {
                continue;
            }
            boolean hasNext =
                    round.getItems().stream()
                            .anyMatch(
                                    item ->
                                            item.getSelectedOption() == null
                                                    && available.contains(item.getQuestionId()));
            if (hasNext) {
                return state;
            }
            mapper.finish(user, round.getId());
        }

        // 先覆盖未答过的题，刷完题库后优先复习最久没见的题。
        Map<Long, Instant> lastSeen = new HashMap<>();
        for (Session round : state.sessions()) {
            if (isStudyTest(round.getMode()) && ACTIVE_STATUS.equals(round.getStatus())) {
                continue;
            }
            for (Item item : round.getItems()) {
                if (item.getAnsweredAt() != null) {
                    lastSeen.merge(
                            item.getQuestionId(),
                            Instant.parse(item.getAnsweredAt()),
                            (left, right) -> left.isAfter(right) ? left : right);
                }
            }
        }
        Collections.shuffle(pool);
        pool.sort(
                Comparator.comparing(
                                (Question question) ->
                                        lastSeen.getOrDefault(question.getId(), Instant.EPOCH))
                        .thenComparing(
                                question ->
                                        !Objects.equals(
                                                question.getTextbookEdition(), textbook)));
        create(
                user,
                bank,
                QUICK_MODE,
                "随手刷",
                null,
                today(),
                ACTIVE_STATUS,
                0,
                false,
                pool.subList(0, Math.min(STUDY_ROUND_SIZE, pool.size())),
                Map.of());
        return workspace(user, bank);
    }

    private Workspace startStudyRound(
            String user,
            long bank,
            StartRequest request,
            int textbook,
            Map<String, Set<String>> studyModules) {
        lock(user);
        Workspace workspace = workspace(user, bank);
        String mode = request.mode();
        String scope = blankToNull(request.category());
        if (!MOCK_MODE.equals(mode) && scope == null) {
            throw error(HttpStatus.BAD_REQUEST, "请选择练测范围");
        }
        if (workspace.sessions().stream()
                .anyMatch(
                        session ->
                                ACTIVE_STATUS.equals(session.getStatus())
                                        && mode.equals(session.getMode())
                                        && Objects.equals(scope, session.getCategory()))) {
            return workspace;
        }
        List<Question> all = questions(bank);
        List<Question> pool =
                switch (mode) {
                    case SECTION_MODE ->
                            all.stream()
                                    .filter(
                                            question ->
                                                    scope.equals(
                                                            question.getCategory()
                                                                    + SECTION_SEPARATOR
                                                                    + Objects.toString(
                                                                                    question
                                                                                            .getSubcategory(),
                                                                                    "")
                                                                            .trim()))
                                    .toList();
                    case MODULE_TEST_MODE ->
                            all.stream()
                                    .filter(
                                            question ->
                                                    isInStudyModule(
                                                            studyModules,
                                                            scope,
                                                            question.getCategory()))
                                    .toList();
                    case MOCK_MODE -> all;
                    case CHAPTER_WRONG_MODE -> {
                        Set<String> wrongCodes =
                                workspace.wrong().stream()
                                        .map(Wrong::getCode)
                                        .collect(Collectors.toSet());
                        yield all.stream()
                                .filter(question -> scope.equals(question.getCategory()))
                                .filter(question -> wrongCodes.contains(question.getCode()))
                                .toList();
                    }
                    default ->
                            all.stream()
                                    .filter(question -> scope.equals(question.getCategory()))
                                    .toList();
                };
        if (pool.isEmpty()) {
            throw error(HttpStatus.BAD_REQUEST, "当前范围没有可用题目");
        }
        List<Question> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled);
        if (!CHAPTER_WRONG_MODE.equals(mode)) {
            shuffled.sort(
                    Comparator.comparing(
                            question ->
                                    !Objects.equals(
                                            question.getTextbookEdition(), textbook)));
        }
        int limit =
                switch (mode) {
                    case MODULE_TEST_MODE -> MODULE_TEST_SIZE;
                    case MOCK_MODE -> MOCK_SIZE;
                    default -> STUDY_ROUND_SIZE;
                };
        String title =
                switch (mode) {
                    case CHAPTER_MODE -> scope + " · 章练";
                    case SECTION_MODE -> scope.replace(SECTION_SEPARATOR, " · ");
                    case CHAPTER_TEST_MODE -> scope + " · 章测";
                    case MODULE_TEST_MODE -> scope + " · 模块测";
                    case CHAPTER_WRONG_MODE -> scope + " · 错题重练";
                    default -> "综合知识 · 模拟测试";
                };
        create(
                user,
                bank,
                mode,
                title,
                scope,
                today(),
                ACTIVE_STATUS,
                0,
                false,
                shuffled.subList(0, Math.min(limit, shuffled.size())),
                Map.of());
        return workspace(user, bank);
    }

    private boolean isInStudyModule(
            Map<String, Set<String>> studyModules, String module, String category) {
        if (OTHER_STUDY_MODULE.equals(module)) {
            return studyModules.entrySet().stream()
                    .filter(entry -> !OTHER_STUDY_MODULE.equals(entry.getKey()))
                    .noneMatch(entry -> entry.getValue().contains(category));
        }
        return studyModules.getOrDefault(module, Set.of()).contains(category);
    }

    @Transactional
    public Workspace restart(String user, String code, long session) {
        lock(user);
        long bank = bank(code);
        Session s = own(user, bank, session);
        if (!s.getMode().equals(DAILY_MODE) || !s.getStatus().equals("finished")) {
            throw error(HttpStatus.CONFLICT, "请先结束本轮每日练习");
        }
        Session latest =
                workspace(user, bank).sessions().stream()
                        .filter(
                                r ->
                                        r.getMode().equals(DAILY_MODE)
                                                && r.getPracticeDate().equals(today()))
                        .findFirst()
                        .orElse(null);
        if (latest != null && latest.getId() != session) {
            return workspace(user, bank);
        }
        return start(user, bank, new StartRequest(DAILY_MODE, null), true, textbook(code));
    }

    private void create(
            String user,
            long bank,
            String mode,
            String title,
            String category,
            LocalDate date,
            String status,
            int cursor,
            boolean imported,
            List<Question> questions,
            Map<String, String> answers) {
        Session s = new Session();
        s.setMode(mode);
        s.setTitle(title);
        s.setCategory(category);
        s.setPracticeDate(date);
        s.setStatus(status);
        s.setCursor(Math.min(cursor, Math.max(0, questions.size() - 1)));
        s.setLegacyImported(imported);
        long id = mapper.insertSession(user, bank, s);
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            Item item = new Item();
            item.setQuestionId(q.getId());
            item.setPosition(i);
            item.setCorrectOption(q.answer());
            String pick = answers.get(q.getCode());
            item.setSelectedOption(pick);
            item.setIsCorrect(pick == null ? null : pick.equals(q.answer()));
            mapper.insertItem(id, item);
        }
    }

    @Transactional
    public Workspace answer(String user, long bank, long session, AnswerRequest request) {
        lock(user);
        Session s = own(user, bank, session);
        if (request == null
                || request.optionKey() == null
                || !Set.of("A", "B", "C", "D").contains(request.optionKey())) {
            throw error(HttpStatus.BAD_REQUEST, "选项不正确");
        }
        Item item =
                s.getItems().stream()
                        .filter(i -> i.getCode().equals(request.questionCode()))
                        .findFirst()
                        .orElseThrow(() -> error(HttpStatus.BAD_REQUEST, "题目不属于本轮练习"));
        if (item.getSelectedOption() != null) {
            if (item.getSelectedOption().equals(request.optionKey())) {
                return workspace(user, bank);
            }
            if (isStudyTest(s.getMode()) && ACTIVE_STATUS.equals(s.getStatus())) {
                mapper.reviseTestAnswer(session, item.getQuestionId(), request.optionKey());
                mapper.cursor(user, session, item.getPosition());
                return workspace(user, bank);
            }
            throw error(HttpStatus.CONFLICT, "本题已经作答，请刷新后查看结果");
        }
        if (!s.getStatus().equals(ACTIVE_STATUS)) {
            throw error(HttpStatus.CONFLICT, "本轮已结束");
        }
        if (mapper.answer(session, item.getQuestionId(), request.optionKey()) == 1) {
            if (!isStudyTest(s.getMode())) {
                recordProgress(user, item, request.optionKey(), s.getMode());
            }
            mapper.cursor(user, session, item.getPosition());
            if (QUICK_MODE.equals(s.getMode())
                    && s.getItems().stream()
                            .allMatch(
                                    candidate ->
                                            candidate == item
                                                    || candidate.getSelectedOption() != null)) {
                mapper.finish(user, session);
            }
        }
        return workspace(user, bank);
    }

    @Transactional
    public Workspace cursor(String user, long bank, long session, CursorRequest request) {
        lock(user);
        Session s = own(user, bank, session);
        if (request == null
                || request.cursor() == null
                || request.cursor() < 0
                || request.cursor() >= s.getItems().size()) {
            throw error(HttpStatus.BAD_REQUEST, "题目位置不正确");
        }
        mapper.cursor(user, session, request.cursor());
        return workspace(user, bank);
    }

    @Transactional
    public Workspace finish(String user, long bank, long session) {
        lock(user);
        Session round = own(user, bank, session);
        mapper.finish(user, session);
        if (ACTIVE_STATUS.equals(round.getStatus()) && isStudyTest(round.getMode())) {
            for (Item item : round.getItems()) {
                if (item.getSelectedOption() != null) {
                    recordProgress(user, item, item.getSelectedOption(), round.getMode());
                }
            }
        }
        return workspace(user, bank);
    }

    private boolean isStudyTest(String mode) {
        return CHAPTER_TEST_MODE.equals(mode)
                || MODULE_TEST_MODE.equals(mode)
                || MOCK_MODE.equals(mode);
    }

    private void recordProgress(String user, Item item, String selectedOption, String mode) {
        boolean correct = selectedOption.equals(item.getCorrectOption());
        mapper.progress(user, item.getQuestionId(), correct, selectedOption, today());
        if (correct
                && (isStudyTest(mode)
                        || CHAPTER_WRONG_MODE.equals(mode)
                        || WRONG_MODE.equals(mode))) {
            mapper.retireReviewedWrong(user, item.getQuestionId(), WRONG_REVIEW_DAYS);
        }
    }

    @Transactional
    public Workspace clearWrong(String user, long bank) {
        lock(user);
        mapper.clearWrong(user, bank);
        return workspace(user, bank);
    }

}

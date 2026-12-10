package com.jiean.project.quiz.service;

import com.jiean.project.files.entity.FileRecord;
import com.jiean.project.files.service.FileService;
import com.jiean.project.quiz.constant.QuizFigureConstants;
import com.jiean.project.quiz.dto.AttachQuizFigureRequest;
import com.jiean.project.quiz.entity.QuizQuestionFigure;
import com.jiean.project.quiz.mapper.QuizFigureMapper;
import com.jiean.project.quiz.vo.QuizFigureVO;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 管理题图关联，并在读取文件前核对题库引用。
 *
 * @author ekko
 */
@Service
@RequiredArgsConstructor
public class QuizFigureService {
    private final QuizFigureMapper mapper;
    private final FileService files;

    @Transactional(readOnly = true)
    public Map<Long, List<QuizFigureVO>> inBank(long bank) {
        return mapper.inBank(bank, QuizFigureConstants.ACTIVE_QUESTION_STATUS).stream()
                .collect(
                        Collectors.groupingBy(
                                QuizQuestionFigure::getQuestionId,
                                Collectors.mapping(
                                        f ->
                                                new QuizFigureVO(
                                                        f.getQuestionId(),
                                                        f.getFileId(),
                                                        f.getCaption(),
                                                        f.getSortOrder()),
                                        Collectors.toList())));
    }

    @Transactional(readOnly = true)
    public FileRecord requireFigure(long questionId, long fileId, String bankCode) {
        if (!mapper.linked(
                questionId,
                fileId,
                bankCode,
                QuizFigureConstants.ACTIVE_QUESTION_STATUS)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "题图不存在");
        }
        return files.requireReferencedImage(fileId);
    }

    @Transactional
    public void attach(
            String user,
            long questionId,
            AttachQuizFigureRequest request,
            String bankCode,
            boolean admin) {
        if (request == null || request.fileId() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "图片资源编号不正确");
        }
        if (mapper.lockActiveQuestion(
                        questionId,
                        bankCode,
                        QuizFigureConstants.ACTIVE_QUESTION_STATUS)
                == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        FileRecord file = files.requireFile(user, request.fileId(), admin);
        files.requireReferencedImage(file.getId());
        String caption =
                request.caption() == null || request.caption().isBlank()
                        ? file.getOriginalName()
                        : request.caption().strip();
        if (caption.length() > QuizFigureConstants.MAX_CAPTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "题图说明过长");
        }
        QuizQuestionFigure figure = new QuizQuestionFigure();
        figure.setQuestionId(questionId);
        figure.setFileId(file.getId());
        figure.setCaption(caption);
        figure.setSortOrder(mapper.nextOrder(questionId));
        mapper.attach(figure);
    }
}

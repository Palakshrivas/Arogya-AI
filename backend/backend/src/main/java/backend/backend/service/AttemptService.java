package backend.backend.service;

import backend.backend.dto.AttemptRequest;
import backend.backend.dto.AttemptResponse;
import backend.backend.entity.Attempt;
import backend.backend.entity.History;
import backend.backend.entity.Mistake;
import backend.backend.entity.Progress;
import backend.backend.entity.Question;
import backend.backend.entity.User;
import backend.backend.enums.CorrectOption;
import backend.backend.exception.ResourceNotFoundException;
import backend.backend.repository.AttemptRepository;
import backend.backend.repository.HistoryRepository;
import backend.backend.repository.MistakeRepository;
import backend.backend.repository.ProgressRepository;
import backend.backend.repository.QuestionRepository;
import backend.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AttemptService {

    private final AttemptRepository attemptRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;
    private final HistoryRepository historyRepository;
    private final ProgressRepository progressRepository;
    private final MistakeRepository mistakeRepository;

    public AttemptService(
            AttemptRepository attemptRepository,
            QuestionRepository questionRepository,
            UserRepository userRepository,
            HistoryRepository historyRepository,
            ProgressRepository progressRepository,
            MistakeRepository mistakeRepository
    ) {
        this.attemptRepository = attemptRepository;
        this.questionRepository = questionRepository;
        this.userRepository = userRepository;
        this.historyRepository = historyRepository;
        this.progressRepository = progressRepository;
        this.mistakeRepository = mistakeRepository;
    }

    @Transactional
    public AttemptResponse submitAttempt(
            String email,
            AttemptRequest request
    ) {
        if (request.getSelectedAnswer() == null) {
            throw new IllegalArgumentException("Selected answer cannot be null");
        }

        String normalizedSelectedAnswer = request.getSelectedAnswer().trim().toUpperCase();
        if (!normalizedSelectedAnswer.matches("^[A-D]$")) {
            throw new IllegalArgumentException("Selected answer must be one of A, B, C, D");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        Question question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> new ResourceNotFoundException("Question not found with id: " + request.getQuestionId()));

        CorrectOption correctOption = question.getCorrectAnswer();
        String correctAnswerStr = correctOption != null ? correctOption.name() : null;
        boolean isCorrect = correctAnswerStr != null && correctAnswerStr.equalsIgnoreCase(normalizedSelectedAnswer);

        Attempt attempt = new Attempt();
        attempt.setUser(user);
        attempt.setQuestion(question);
        attempt.setSelectedAnswer(normalizedSelectedAnswer);
        attempt.setCorrect(isCorrect);
        attempt.setAttemptedAt(LocalDateTime.now());

        Attempt savedAttempt = attemptRepository.save(attempt);

        String subjectName = (question.getSubject() != null && question.getSubject().getName() != null && !question.getSubject().getName().isBlank())
                ? question.getSubject().getName()
                : "Unknown";

        String chapterName = (question.getChapter() != null && question.getChapter().getName() != null && !question.getChapter().getName().isBlank())
                ? question.getChapter().getName()
                : "Unknown";

        String examName = (question.getExam() != null)
                ? question.getExam().name()
                : "Unknown";

        // 1. Create History row from server data
        History history = new History();
        history.setUser(user);
        history.setQuestion(question);
        history.setExam(examName);
        history.setSubject(subjectName);
        history.setChapter(chapterName);
        history.setSelectedAnswer(normalizedSelectedAnswer);
        history.setCorrectAnswer(correctAnswerStr);
        history.setCorrect(isCorrect);
        history.setTimeTaken(request.getTimeTaken());
        history.setAttemptedAt(savedAttempt.getAttemptedAt());
        historyRepository.save(history);

        // 2. Upsert Progress for (user, subject, exam)
        Progress progress = progressRepository
                .findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(user.getId(), subjectName, examName)
                .orElseGet(() -> {
                    Progress p = new Progress();
                    p.setUser(user);
                    p.setSubject(subjectName);
                    p.setExam(examName);
                    p.setQuestionsAttempted(0);
                    p.setCorrectAnswers(0);
                    p.setIncorrectAnswers(0);
                    p.setStudyTimeMinutes(0);
                    return p;
                });

        int attempted = (progress.getQuestionsAttempted() != null ? progress.getQuestionsAttempted() : 0) + 1;
        int correctCount = (progress.getCorrectAnswers() != null ? progress.getCorrectAnswers() : 0) + (isCorrect ? 1 : 0);
        int incorrectCount = (progress.getIncorrectAnswers() != null ? progress.getIncorrectAnswers() : 0) + (isCorrect ? 0 : 1);

        progress.setQuestionsAttempted(attempted);
        progress.setCorrectAnswers(correctCount);
        progress.setIncorrectAnswers(incorrectCount);

        double accuracy = BigDecimal.valueOf((correctCount * 100.0) / attempted)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
        progress.setAccuracy(accuracy);
        progress.setLastUpdated(LocalDateTime.now());
        progressRepository.save(progress);

        // 3. Upsert Mistake if wrong; do not delete if correct
        if (!isCorrect) {
            Mistake mistake = mistakeRepository.findByUserIdAndQuestionId(user.getId(), question.getId())
                    .orElseGet(() -> {
                        Mistake m = new Mistake();
                        m.setUser(user);
                        m.setQuestion(question);
                        return m;
                    });

            mistake.setQuestionText(question.getQuestionText());
            mistake.setExam(examName);
            mistake.setSubject(subjectName);
            mistake.setChapter(chapterName);
            mistake.setSelectedAnswer(normalizedSelectedAnswer);
            mistake.setCorrectAnswer(correctAnswerStr);
            mistake.setExplanation(question.getExplanation());
            mistake.setCreatedAt(LocalDateTime.now());
            mistakeRepository.save(mistake);
        }

        return new AttemptResponse(
                savedAttempt.getId(),
                question.getId(),
                savedAttempt.getSelectedAnswer(),
                correctAnswerStr,
                savedAttempt.isCorrect(),
                savedAttempt.getAttemptedAt(),
                question.getExplanation()
        );
    }

    public List<AttemptResponse> getMyAttempts(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        return attemptRepository
                .findByUserOrderByAttemptedAtDesc(user)
                .stream()
                .map(attempt -> new AttemptResponse(
                        attempt.getId(),
                        attempt.getQuestion().getId(),
                        attempt.getSelectedAnswer(),
                        attempt.getQuestion().getCorrectAnswer() != null ? attempt.getQuestion().getCorrectAnswer().name() : null,
                        attempt.isCorrect(),
                        attempt.getAttemptedAt(),
                        attempt.getQuestion().getExplanation()
                ))
                .toList();
    }
}

package backend.backend.service;

import backend.backend.dto.AttemptRequest;
import backend.backend.dto.AttemptResponse;
import backend.backend.entity.*;
import backend.backend.enums.CorrectOption;
import backend.backend.enums.Difficulty;
import backend.backend.enums.ExamType;
import backend.backend.exception.ResourceNotFoundException;
import backend.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttemptServiceTest {

    @Mock
    private AttemptRepository attemptRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private HistoryRepository historyRepository;

    @Mock
    private ProgressRepository progressRepository;

    @Mock
    private MistakeRepository mistakeRepository;

    @InjectMocks
    private AttemptService attemptService;

    private User testUser;
    private Subject testSubject;
    private Chapter testChapter;
    private Question testQuestion;

    @BeforeEach
    void setUp() {
        testUser = new User();
        ReflectionTestUtils.setField(testUser, "id", 1L);
        testUser.setEmail("student@example.com");

        testSubject = new Subject();
        testSubject.setId(10L);
        testSubject.setName("Physics");

        testChapter = new Chapter();
        testChapter.setId(20L);
        testChapter.setName("Kinematics");
        testChapter.setSubject(testSubject);

        testQuestion = new Question();
        testQuestion.setId(100L);
        testQuestion.setQuestionText("What is acceleration?");
        testQuestion.setOptionA("Velocity / Time");
        testQuestion.setOptionB("Displacement / Time");
        testQuestion.setOptionC("Mass * Velocity");
        testQuestion.setOptionD("Force / Distance");
        testQuestion.setCorrectAnswer(CorrectOption.A);
        testQuestion.setExam(ExamType.JEE);
        testQuestion.setDifficulty(Difficulty.EASY);
        testQuestion.setSubject(testSubject);
        testQuestion.setChapter(testChapter);
        testQuestion.setExplanation("Acceleration is the rate of change of velocity.");
    }

    @Test
    @DisplayName("Correct answer updates history and progress, and creates no mistake")
    void submitAttempt_correctAnswer_updatesHistoryAndProgress_andCreatesNoMistake() {
        AttemptRequest request = new AttemptRequest(100L, "A", 25);

        when(userRepository.findByEmail(testUser.getEmail())).thenReturn(Optional.of(testUser));
        when(questionRepository.findById(100L)).thenReturn(Optional.of(testQuestion));
        when(attemptRepository.save(any(Attempt.class))).thenAnswer(invocation -> {
            Attempt a = invocation.getArgument(0);
            a.setId(500L);
            return a;
        });
        when(progressRepository.findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(1L, "Physics", "JEE"))
                .thenReturn(Optional.empty());

        AttemptResponse response = attemptService.submitAttempt(testUser.getEmail(), request);

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(500L);
        assertThat(response.questionId()).isEqualTo(100L);
        assertThat(response.selectedAnswer()).isEqualTo("A");
        assertThat(response.correctAnswer()).isEqualTo("A");
        assertThat(response.correct()).isTrue();
        assertThat(response.explanation()).isEqualTo("Acceleration is the rate of change of velocity.");

        // Verify Attempt saved
        ArgumentCaptor<Attempt> attemptCaptor = ArgumentCaptor.forClass(Attempt.class);
        verify(attemptRepository).save(attemptCaptor.capture());
        assertThat(attemptCaptor.getValue().isCorrect()).isTrue();
        assertThat(attemptCaptor.getValue().getSelectedAnswer()).isEqualTo("A");

        // Verify History saved with server data
        ArgumentCaptor<History> historyCaptor = ArgumentCaptor.forClass(History.class);
        verify(historyRepository).save(historyCaptor.capture());
        History savedHistory = historyCaptor.getValue();
        assertThat(savedHistory.getUser()).isEqualTo(testUser);
        assertThat(savedHistory.getQuestion()).isEqualTo(testQuestion);
        assertThat(savedHistory.getExam()).isEqualTo("JEE");
        assertThat(savedHistory.getSubject()).isEqualTo("Physics");
        assertThat(savedHistory.getChapter()).isEqualTo("Kinematics");
        assertThat(savedHistory.getSelectedAnswer()).isEqualTo("A");
        assertThat(savedHistory.getCorrectAnswer()).isEqualTo("A");
        assertThat(savedHistory.getCorrect()).isTrue();
        assertThat(savedHistory.getTimeTaken()).isEqualTo(25);

        // Verify Progress saved
        ArgumentCaptor<Progress> progressCaptor = ArgumentCaptor.forClass(Progress.class);
        verify(progressRepository).save(progressCaptor.capture());
        Progress savedProgress = progressCaptor.getValue();
        assertThat(savedProgress.getQuestionsAttempted()).isEqualTo(1);
        assertThat(savedProgress.getCorrectAnswers()).isEqualTo(1);
        assertThat(savedProgress.getIncorrectAnswers()).isEqualTo(0);
        assertThat(savedProgress.getAccuracy()).isEqualTo(100.0);
        assertThat(savedProgress.getStudyTimeMinutes()).isEqualTo(0);

        // Verify NO mistake is created or saved
        verify(mistakeRepository, never()).save(any());
        verify(mistakeRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Wrong answer creates one mistake and updates progress with 0% accuracy")
    void submitAttempt_wrongAnswer_createsOneMistake() {
        AttemptRequest request = new AttemptRequest(100L, "B", 40);

        when(userRepository.findByEmail(testUser.getEmail())).thenReturn(Optional.of(testUser));
        when(questionRepository.findById(100L)).thenReturn(Optional.of(testQuestion));
        when(attemptRepository.save(any(Attempt.class))).thenAnswer(invocation -> {
            Attempt a = invocation.getArgument(0);
            a.setId(501L);
            return a;
        });
        when(progressRepository.findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(1L, "Physics", "JEE"))
                .thenReturn(Optional.empty());
        when(mistakeRepository.findByUserIdAndQuestionId(1L, 100L)).thenReturn(Optional.empty());

        AttemptResponse response = attemptService.submitAttempt(testUser.getEmail(), request);

        assertThat(response).isNotNull();
        assertThat(response.correct()).isFalse();
        assertThat(response.selectedAnswer()).isEqualTo("B");
        assertThat(response.correctAnswer()).isEqualTo("A");

        // Verify Progress saved
        ArgumentCaptor<Progress> progressCaptor = ArgumentCaptor.forClass(Progress.class);
        verify(progressRepository).save(progressCaptor.capture());
        Progress savedProgress = progressCaptor.getValue();
        assertThat(savedProgress.getQuestionsAttempted()).isEqualTo(1);
        assertThat(savedProgress.getCorrectAnswers()).isEqualTo(0);
        assertThat(savedProgress.getIncorrectAnswers()).isEqualTo(1);
        assertThat(savedProgress.getAccuracy()).isEqualTo(0.0);

        // Verify Mistake saved
        ArgumentCaptor<Mistake> mistakeCaptor = ArgumentCaptor.forClass(Mistake.class);
        verify(mistakeRepository).save(mistakeCaptor.capture());
        Mistake savedMistake = mistakeCaptor.getValue();
        assertThat(savedMistake.getUser()).isEqualTo(testUser);
        assertThat(savedMistake.getQuestion()).isEqualTo(testQuestion);
        assertThat(savedMistake.getQuestionText()).isEqualTo("What is acceleration?");
        assertThat(savedMistake.getExam()).isEqualTo("JEE");
        assertThat(savedMistake.getSubject()).isEqualTo("Physics");
        assertThat(savedMistake.getChapter()).isEqualTo("Kinematics");
        assertThat(savedMistake.getSelectedAnswer()).isEqualTo("B");
        assertThat(savedMistake.getCorrectAnswer()).isEqualTo("A");
        assertThat(savedMistake.getExplanation()).isEqualTo("Acceleration is the rate of change of velocity.");
    }

    @Test
    @DisplayName("Repeated wrong answer updates existing mistake without duplicating or throwing")
    void submitAttempt_repeatedWrongAnswer_updatesExistingMistakeWithoutDuplicatingOrThrowing() {
        AttemptRequest request = new AttemptRequest(100L, "C", 30);

        Mistake existingMistake = new Mistake();
        existingMistake.setId(99L);
        existingMistake.setUser(testUser);
        existingMistake.setQuestion(testQuestion);
        existingMistake.setSelectedAnswer("B");
        existingMistake.setCreatedAt(LocalDateTime.now().minusDays(1));

        when(userRepository.findByEmail(testUser.getEmail())).thenReturn(Optional.of(testUser));
        when(questionRepository.findById(100L)).thenReturn(Optional.of(testQuestion));
        when(attemptRepository.save(any(Attempt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(progressRepository.findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(1L, "Physics", "JEE"))
                .thenReturn(Optional.empty());
        when(mistakeRepository.findByUserIdAndQuestionId(1L, 100L)).thenReturn(Optional.of(existingMistake));

        AttemptResponse response = attemptService.submitAttempt(testUser.getEmail(), request);

        assertThat(response.correct()).isFalse();
        assertThat(response.selectedAnswer()).isEqualTo("C");

        // Verify mistakeRepository.save was called with the existing instance
        verify(mistakeRepository).save(existingMistake);
        assertThat(existingMistake.getSelectedAnswer()).isEqualTo("C");
        assertThat(existingMistake.getCorrectAnswer()).isEqualTo("A");
    }

    @Test
    @DisplayName("Invalid option rejected: throws IllegalArgumentException and performs no DB writes")
    void submitAttempt_invalidOption_rejected() {
        AttemptRequest invalidOptionE = new AttemptRequest(100L, "E");
        AttemptRequest invalidNumeric = new AttemptRequest(100L, "1");
        AttemptRequest invalidWord = new AttemptRequest(100L, "invalid");
        AttemptRequest nullOption = new AttemptRequest(100L, null);

        assertThrows(IllegalArgumentException.class, () ->
                attemptService.submitAttempt(testUser.getEmail(), invalidOptionE));
        assertThrows(IllegalArgumentException.class, () ->
                attemptService.submitAttempt(testUser.getEmail(), invalidNumeric));
        assertThrows(IllegalArgumentException.class, () ->
                attemptService.submitAttempt(testUser.getEmail(), invalidWord));
        assertThrows(IllegalArgumentException.class, () ->
                attemptService.submitAttempt(testUser.getEmail(), nullOption));

        verifyNoInteractions(userRepository, questionRepository, attemptRepository,
                historyRepository, progressRepository, mistakeRepository);
    }

    @Test
    @DisplayName("Accuracy calculation: rounds accurately to 2 decimal places")
    void submitAttempt_accuracyMath_roundedToTwoDecimals() {
        // Scenario 1: Existing 1 correct out of 2 attempts (50%). Adding 1 correct -> 2/3 = 66.67%
        Progress existingProgress1 = new Progress();
        existingProgress1.setUser(testUser);
        existingProgress1.setSubject("Physics");
        existingProgress1.setExam("JEE");
        existingProgress1.setQuestionsAttempted(2);
        existingProgress1.setCorrectAnswers(1);
        existingProgress1.setIncorrectAnswers(1);
        existingProgress1.setStudyTimeMinutes(15);

        AttemptRequest request1 = new AttemptRequest(100L, "A");

        when(userRepository.findByEmail(testUser.getEmail())).thenReturn(Optional.of(testUser));
        when(questionRepository.findById(100L)).thenReturn(Optional.of(testQuestion));
        when(attemptRepository.save(any(Attempt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(progressRepository.findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(1L, "Physics", "JEE"))
                .thenReturn(Optional.of(existingProgress1));

        attemptService.submitAttempt(testUser.getEmail(), request1);

        assertThat(existingProgress1.getQuestionsAttempted()).isEqualTo(3);
        assertThat(existingProgress1.getCorrectAnswers()).isEqualTo(2);
        assertThat(existingProgress1.getIncorrectAnswers()).isEqualTo(1);
        assertThat(existingProgress1.getAccuracy()).isEqualTo(66.67);
        assertThat(existingProgress1.getStudyTimeMinutes()).isEqualTo(15); // unchanged

        // Scenario 2: Existing 1 correct out of 6 attempts. Adding 1 incorrect -> 1/7 = 14.29%
        Progress existingProgress2 = new Progress();
        existingProgress2.setUser(testUser);
        existingProgress2.setSubject("Physics");
        existingProgress2.setExam("JEE");
        existingProgress2.setQuestionsAttempted(6);
        existingProgress2.setCorrectAnswers(1);
        existingProgress2.setIncorrectAnswers(5);

        AttemptRequest request2 = new AttemptRequest(100L, "B");
        when(progressRepository.findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(1L, "Physics", "JEE"))
                .thenReturn(Optional.of(existingProgress2));
        when(mistakeRepository.findByUserIdAndQuestionId(1L, 100L)).thenReturn(Optional.empty());

        attemptService.submitAttempt(testUser.getEmail(), request2);

        assertThat(existingProgress2.getQuestionsAttempted()).isEqualTo(7);
        assertThat(existingProgress2.getCorrectAnswers()).isEqualTo(1);
        assertThat(existingProgress2.getIncorrectAnswers()).isEqualTo(6);
        assertThat(existingProgress2.getAccuracy()).isEqualTo(14.29);
    }

    @Test
    @DisplayName("Normalizes selected answer: trims whitespace and converts to uppercase")
    void submitAttempt_normalizesSelectedAnswer() {
        AttemptRequest request = new AttemptRequest(100L, "  a  ");

        when(userRepository.findByEmail(testUser.getEmail())).thenReturn(Optional.of(testUser));
        when(questionRepository.findById(100L)).thenReturn(Optional.of(testQuestion));
        when(attemptRepository.save(any(Attempt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(progressRepository.findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(1L, "Physics", "JEE"))
                .thenReturn(Optional.empty());

        AttemptResponse response = attemptService.submitAttempt(testUser.getEmail(), request);

        assertThat(response.correct()).isTrue();
        assertThat(response.selectedAnswer()).isEqualTo("A");
    }

    @Test
    @DisplayName("Missing subject and chapter names default to Unknown")
    void submitAttempt_whenSubjectAndChapterNull_defaultsToUnknown() {
        Question orphanQuestion = new Question();
        orphanQuestion.setId(200L);
        orphanQuestion.setQuestionText("General question");
        orphanQuestion.setCorrectAnswer(CorrectOption.D);
        orphanQuestion.setSubject(null);
        orphanQuestion.setChapter(null);
        orphanQuestion.setExam(null);

        AttemptRequest request = new AttemptRequest(200L, "D");

        when(userRepository.findByEmail(testUser.getEmail())).thenReturn(Optional.of(testUser));
        when(questionRepository.findById(200L)).thenReturn(Optional.of(orphanQuestion));
        when(attemptRepository.save(any(Attempt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(progressRepository.findByUserIdAndSubjectIgnoreCaseAndExamIgnoreCase(1L, "Unknown", "Unknown"))
                .thenReturn(Optional.empty());

        attemptService.submitAttempt(testUser.getEmail(), request);

        ArgumentCaptor<History> historyCaptor = ArgumentCaptor.forClass(History.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getSubject()).isEqualTo("Unknown");
        assertThat(historyCaptor.getValue().getChapter()).isEqualTo("Unknown");
        assertThat(historyCaptor.getValue().getExam()).isEqualTo("Unknown");

        ArgumentCaptor<Progress> progressCaptor = ArgumentCaptor.forClass(Progress.class);
        verify(progressRepository).save(progressCaptor.capture());
        assertThat(progressCaptor.getValue().getSubject()).isEqualTo("Unknown");
        assertThat(progressCaptor.getValue().getExam()).isEqualTo("Unknown");
    }

    @Test
    @DisplayName("User not found throws ResourceNotFoundException")
    void submitAttempt_userNotFound_throwsResourceNotFoundException() {
        AttemptRequest request = new AttemptRequest(100L, "A");
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                attemptService.submitAttempt("unknown@example.com", request));
    }

    @Test
    @DisplayName("Question not found throws ResourceNotFoundException")
    void submitAttempt_questionNotFound_throwsResourceNotFoundException() {
        AttemptRequest request = new AttemptRequest(999L, "A");
        when(userRepository.findByEmail(testUser.getEmail())).thenReturn(Optional.of(testUser));
        when(questionRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                attemptService.submitAttempt(testUser.getEmail(), request));
    }
}

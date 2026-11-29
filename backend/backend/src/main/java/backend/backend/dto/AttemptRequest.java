package backend.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public class AttemptRequest {

    @NotNull(message = "Question ID is required")
    private Long questionId;

    @NotBlank(message = "Selected answer is required")
    @Pattern(regexp = "^\\s*[A-Da-d]\\s*$", message = "Selected answer must be one of A, B, C, D")
    private String selectedAnswer;

    private Integer timeTaken;

    public AttemptRequest() {
    }

    public AttemptRequest(Long questionId, String selectedAnswer) {
        this.questionId = questionId;
        this.selectedAnswer = selectedAnswer;
    }

    public AttemptRequest(Long questionId, String selectedAnswer, Integer timeTaken) {
        this.questionId = questionId;
        this.selectedAnswer = selectedAnswer;
        this.timeTaken = timeTaken;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public String getSelectedAnswer() {
        return selectedAnswer;
    }

    public Integer getTimeTaken() {
        return timeTaken;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }

    public void setSelectedAnswer(String selectedAnswer) {
        this.selectedAnswer = selectedAnswer;
    }

    public void setTimeTaken(Integer timeTaken) {
        this.timeTaken = timeTaken;
    }
}

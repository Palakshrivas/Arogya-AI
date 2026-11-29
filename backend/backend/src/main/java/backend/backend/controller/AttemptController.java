package backend.backend.controller;

import backend.backend.dto.AttemptRequest;
import backend.backend.dto.AttemptResponse;
import backend.backend.service.AttemptService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/attempts")
public class AttemptController {

    private final AttemptService attemptService;

    public AttemptController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    @PostMapping
    public ResponseEntity<AttemptResponse> submitAttempt(
            Authentication authentication,
            @Valid @RequestBody AttemptRequest request
    ) {
        return ResponseEntity.ok(
                attemptService.submitAttempt(
                        authentication.getName(),
                        request
                )
        );
    }

    @GetMapping
    public ResponseEntity<List<AttemptResponse>> getMyAttempts(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                attemptService.getMyAttempts(
                        authentication.getName()
                )
        );
    }
}

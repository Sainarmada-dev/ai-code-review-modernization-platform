package dev.sainarmada.review.api;
import dev.sainarmada.review.core.ReviewEngine;
import dev.sainarmada.review.core.RemediationPlan;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
class ReviewController {
    record Request(Map<String,String> files, boolean ai) {}
    record Response(ReviewEngine.Review review, OllamaAdvisor.Advice advice, RemediationPlan plan) {}
    private final ReviewEngine engine;
    private final OllamaAdvisor advisor;
    ReviewController(ReviewEngine engine,OllamaAdvisor advisor) { this.engine=engine; this.advisor=advisor; }
    @GetMapping("/health")
    Map<String,String> health() { return Map.of("status","UP"); }

    @PostMapping(value="/review",consumes=MediaType.APPLICATION_JSON_VALUE,produces=MediaType.APPLICATION_JSON_VALUE)
    Response review(@RequestBody Request request) throws IOException {
        var report=engine.scan(request.files());
        return new Response(report,advisor.advise(report,request.ai()),RemediationPlan.from(report));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String,String>> badInput(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("error",error.getMessage()));
    }
}

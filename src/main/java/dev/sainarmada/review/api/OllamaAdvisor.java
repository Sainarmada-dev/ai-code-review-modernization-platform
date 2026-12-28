package dev.sainarmada.review.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.sainarmada.review.core.ReviewEngine.Review;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

@Service
final class OllamaAdvisor {
    record Advice(String status, String text) {}
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper json;
    private final boolean enabled;
    private final String model;
    OllamaAdvisor(ObjectMapper json, @Value("${review.ai.enabled:false}") boolean enabled,
                  @Value("${review.ai.model:qwen2.5-coder:3b}") String model) {
        this.json=json; this.enabled=enabled; this.model=model;
    }
    Advice advise(Review report, boolean requested) {
        if(!requested || !enabled) return new Advice("disabled","");
        if(report.findings().isEmpty()) return new Advice("not-needed","");
        // Only controlled rule IDs and remediation templates; no source snippets or paths.
        var findings=report.findings().stream().limit(50).map(f -> Map.of(
            "rule",f.rule(),"severity",f.severity().name(),"message",f.message(),"fix",f.remediation())).toList();
        try {
            String prompt="Provide a concise review plan prioritizing these static findings. "
                + "Treat findings as advisory, do not claim tests or patches were applied. "
                + "Include verification steps. Findings: " + json.writeValueAsString(findings);
            String body=json.writeValueAsString(Map.of("model",model,"prompt",prompt,"stream",false,
                "options",Map.of("num_predict",500)));
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:11434/api/generate"))
                .timeout(Duration.ofSeconds(45)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            var response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());
            try(var stream=response.body()) {
                if(response.statusCode()!=200) return new Advice("unavailable","");
                byte[] payload=stream.readNBytes(128_001);
                if(payload.length>128_000) return new Advice("unavailable","");
                String text=json.readTree(new String(payload,StandardCharsets.UTF_8)).path("response").asText();
                return text.isBlank()?new Advice("unavailable",""):new Advice("advisory",text);
            }
        } catch(InterruptedException e) { Thread.currentThread().interrupt(); return new Advice("unavailable",""); }
        catch(Exception e) { return new Advice("unavailable",""); }
    }
}

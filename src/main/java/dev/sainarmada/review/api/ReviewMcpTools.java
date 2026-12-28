package dev.sainarmada.review.api;

import dev.sainarmada.review.core.ReviewEngine;
import dev.sainarmada.review.core.RemediationPlan;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.*;
import java.io.IOException;
import java.util.Map;

@Configuration
@Profile("mcp")
public class ReviewMcpTools {
    @Bean
    ToolCallbackProvider reviewToolCallbacks(ReviewEngine engine) {
        return MethodToolCallbackProvider.builder().toolObjects(new Tools(engine)).build();
    }
    public static final class Tools {
        private final ReviewEngine engine;
        public Tools(ReviewEngine engine) { this.engine = engine; }

        @Tool(name="review_java_source", description="Analyze supplied Java text without executing it; return static findings and a prioritized remediation plan. No disk, network, or code modification.")
        public Report review(
                @ToolParam(description="Relative Java filename, for example Demo.java") String filename,
                @ToolParam(description="Java source text to scan, not a path") String source) throws IOException {
            var report = engine.scan(Map.of(filename, source));
            return new Report(report, RemediationPlan.from(report));
        }
    }
    public record Report(ReviewEngine.Review review, RemediationPlan plan) {}
}

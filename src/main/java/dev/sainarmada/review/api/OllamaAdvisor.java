package dev.sainarmada.review.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.sainarmada.review.core.RemediationPlan;
import dev.sainarmada.review.core.ReviewEngine.Review;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
final class OllamaAdvisor {
    record Action(String rule, String recommendation, String verification) {}
    record Advice(String status, String text, List<Action> actions) {}
    private final ObjectMapper json;
    private final ObjectProvider<ChatModel> model;
    private final boolean enabled;

    OllamaAdvisor(ObjectMapper json, ObjectProvider<ChatModel> model,
                  @Value("${review.ai.enabled:false}") boolean enabled) {
        this.json=json; this.model=model; this.enabled=enabled;
    }

    Advice advise(Review report, boolean requested) {
        if (!requested || !enabled) return new Advice("disabled","",List.of());
        if (report.findings().isEmpty()) return new Advice("not-needed","",List.of());
        try {
            var chat = model.getIfAvailable();
            if (chat == null) return new Advice("unavailable","",List.of());
            // No filename, source, secret or user-controlled instruction is sent to the model.
            var tasks=RemediationPlan.from(report).tasks().stream().limit(20).toList();
            String prompt="You are a Java review assistant. Return JSON only: "
                + "{\"actions\":[{\"rule\":\"<existing rule>\",\"recommendation\":\"<concise proposal>\","
                + "\"verification\":\"<verification steps>\"}]}. Never claim a patch was applied or tests ran. "
                + "Return at most 20 proposed actions, referencing only supplied rule IDs. Tasks: "
                + json.writeValueAsString(tasks);
            String raw = chat.call(prompt);
            if (raw == null || raw.isBlank() || raw.length()>32_000)
                return new Advice("invalid-response","",List.of());
            var root=json.readTree(raw);
            if (root == null || !root.path("actions").isArray())
                return new Advice("invalid-response","",List.of());
            Set<String> allowed = new HashSet<>();
            tasks.forEach(t -> allowed.add(t.rule()));
            List<Action> actions=new ArrayList<>();
            for (var item : root.path("actions")) {
                String rule=item.path("rule").asText("");
                String recommendation=item.path("recommendation").asText("");
                String verification=item.path("verification").asText("");
                if (allowed.remove(rule) && !recommendation.isBlank() && recommendation.length()<=1200
                        && !verification.isBlank() && verification.length()<=1200)
                    actions.add(new Action(rule,recommendation,verification));
                if (actions.size()>=20) break;
            }
            if (actions.isEmpty()) return new Advice("invalid-response","",List.of());
            return new Advice("advisory","Unverified model suggestions. Review and test before applying.",List.copyOf(actions));
        } catch (Exception e) {
            return new Advice("unavailable","",List.of());
        }
    }
}

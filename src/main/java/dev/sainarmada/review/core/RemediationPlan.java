package dev.sainarmada.review.core;

import java.util.*;
import static dev.sainarmada.review.core.ReviewEngine.*;

public record RemediationPlan(String gate, Map<Severity, Long> severityCounts, List<Task> tasks) {
    public record Task(String rule, Severity severity, String category, long occurrences,
                       String recommendation, String verification) {}

    public static RemediationPlan from(Review review) {
        var counts = new EnumMap<Severity, Long>(Severity.class);
        for (var severity : Severity.values()) counts.put(severity, 0L);
        var grouped = new TreeMap<String, List<Finding>>();
        for (var finding : review.findings()) {
            counts.merge(finding.severity(), 1L, Long::sum);
            grouped.computeIfAbsent(finding.rule(), key -> new ArrayList<>()).add(finding);
        }
        var tasks = grouped.values().stream().map(matches -> {
            var f = matches.getFirst();
            String verification = switch (f.category()) {
                case "security" -> "Add regression cases for unsafe input and verify no secret exposure.";
                case "modernization" -> "Compile on Java 21 and rerun compatibility and regression tests.";
                case "syntax" -> "Correct syntax, rescan, and compile the trusted project.";
                default -> "Add or update focused unit tests and rescan.";
            };
            return new Task(f.rule(), f.severity(), f.category(), matches.size(), f.remediation(), verification);
        }).sorted(Comparator.comparing(Task::severity).thenComparing(Task::rule)).toList();
        return new RemediationPlan(review.parseErrors() > 0 || review.highCount() > 0 ? "FAIL" : "PASS",
            Collections.unmodifiableMap(counts), tasks);
    }
}

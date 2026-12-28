# AI Code Review & Modernization Platform

A Java 21 portfolio project combining deterministic AST analysis with optional local LLM-assisted remediation. It is a local demonstration, not a production deployment or a replacement for a security scanner.

## Architecture

```mermaid
flowchart LR
    A[Java repository / Git diff] --> B[CLI or REST API]
    B --> C[JDK AST parser]
    C --> D[Rule engine]
    D --> E[Findings with file and line]
    E --> F[Quality gate and report]
    E --> G[Optional local Ollama]
    G --> H[Advisory review plan]
```

## Run without AWS or an AI account

Prerequisites: JDK 21. Maven 3.9+ for the REST API; Python 3.10+ for Git diff helper.

```sh
bash scripts/test-core.sh
java -cp target/core dev.sainarmada.review.core.Main examples/legacy
java -cp target/core dev.sainarmada.review.core.Main examples/legacy --fail-on-high
```

The example intentionally produces findings and fails the high-severity gate. A parse error also causes a nonzero exit; analysis never compiles or executes reviewed source.

## REST API

```sh
mvn verify
mvn spring-boot:run
curl http://localhost:8080/api/v1/health
curl -X POST http://localhost:8080/api/v1/review \
  -H 'Content-Type: application/json' \
  -d '{"files":{"Demo.java":"class Demo { boolean same(String s) { return s == \"yes\"; } }"},"ai":false}'
```

The response contains a review (file count, parse errors and categorized findings) and advisory status. The service binds to loopback by default; it is designed for trusted local use, without authentication or production-grade request/rate limiting.

### Review a pull request locally

Check out the PR branch in your local repository, run the API, and invoke the helper from that checkout:
```sh
python3 /path/to/ai-code-review-modernization-platform/scripts/review-git-diff.py origin/main
```
Uses committed changes between the specified base and HEAD and scans full changed Java files, not only changed lines. It never posts comments or changes code. Exit 1 means high-severity findings or syntax errors. The helper expects local UTF-8 Java files.

### Optional local AI

Install and start Ollama locally, then:
```sh
ollama pull qwen2.5-coder:3b
REVIEW_AI_ENABLED=true mvn spring-boot:run
```
Set `"ai":true` in the API request or add `--ai` to the Git helper. Only static rule metadata (not source or filenames) is sent to the local model. If the model is unavailable, deterministic results still return. Advisory output is unverified and requires human review.

### Docker (API without AI)

```sh
docker build -t code-review .
docker run --rm -p 127.0.0.1:8080:8080 code-review
```

## Rule catalogue

| Rule | Category | Detection |
|---|---|---|
| QUALITY-001 | Quality | Empty catch blocks |
| QUALITY-002 | Quality | String-literal reference comparisons |
| QUALITY-003 | Quality | Direct console printing |
| SEC-001 | Security | Potential hard-coded credentials; value never included |
| SEC-002 | Security | Literal MD5/SHA-1 digest requests |
| SEC-003 | Security | Runtime process execution |
| JAVA21-001 | Modernization | finalize() declarations |
| JAVA21-002 | Modernization | Legacy date/time imports |
| SPRING-001 | Modernization | Selected legacy Java EE namespace imports |

The parser is syntax-only; patterns are heuristics, not type-resolved findings. Check actual usage and validate all migration recommendations with tests. Java 8/11 to 21 dependency upgrades, OpenRewrite automated recipes, vulnerability database integration, Spring AI/MCP, authenticated GitHub webhooks and dashboard are future work, not implemented in this starter.

## Testing and CI

Core smoke tests exercise positive and negative findings, malformed code, input guardrails and no secret disclosure. JUnit wraps the same tests; MockMvc exercises API results and validation. GitHub Actions runs both core tests and Maven verify. No API key, AWS account or cloud deployment required.

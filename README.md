# AI Code Review & Modernization Platform

A Java 21 portfolio project combining deterministic AST analysis, prioritized remediation, OpenRewrite migration previews, Spring AI and a local dashboard. It is a local demonstration, not a production deployment or a replacement for a security scanner.

## Architecture

```mermaid
flowchart LR
    A[Java repository / Git diff] --> B[CLI or REST API]
    B --> C[JDK AST parser]
    C --> D[Rule engine]
    D --> E[Findings with file and line]
    E --> F[Quality gate and report]
    E --> G[Spring AI / local Ollama]
    G --> H[Validated advisory actions]
    E --> I[Deterministic remediation plan]
    B --> J[Local dashboard]
    K[MCP STDIO tools] --> C
    L[Trusted Maven migration sample] --> M[OpenRewrite preview and apply]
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

Open http://127.0.0.1:8080/ in a browser to paste or upload Java sources, filter findings, review prioritized actions and export JSON. The API response contains a review, gate, severity counts, grouped remediation tasks and advisory status. The service binds to loopback by default; it is designed for trusted local use, without authentication or production-grade request/rate limiting.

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
mvn spring-boot:run -Dspring-boot.run.profiles=ai
```
Set `"ai":true` in the API request or add `--ai` to the Git helper. Spring AI uses Ollama without a paid model API. Only grouped rule metadata (not source or filenames) is sent to the local model. Its JSON recommendations are restricted to known rule IDs, de-duplicated, and length-bounded. If unavailable or invalid, deterministic results still return. Advisory output is unverified and requires human review.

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
| SEC-004 | Security | Potential SQL concatenation |
| SEC-005 | Security | Literal ECB cipher mode |
| JAVA21-003 | Modernization | Deprecated currentThread().getId() |
| JAVA21-001 | Modernization | finalize() declarations |
| JAVA21-002 | Modernization | Legacy date/time imports |
| SPRING-001 | Modernization | Selected legacy Java EE namespace imports |

The parser is syntax-only; patterns are heuristics, not type-resolved findings. Check actual usage and validate all migration recommendations with tests. Findings are advisory and do not establish exploitability. The migration demo covers changing the Maven compile release and replacing a deprecated Thread API; it is not a comprehensive Java 8/11 project migration. Dependency vulnerability databases, authenticated GitHub webhooks and production hosting remain outside this portfolio scope.

## Testing and CI

Core smoke tests exercise positive and negative findings, malformed code, input guardrails and no secret disclosure. JUnit additionally tests prioritized remediation, mocked Spring AI responses and MCP tools; MockMvc exercises API results and validation. CI builds and starts the packaged application, checks dashboard assets and REST, exercises MCP initialize/list/call, and runs a disposable OpenRewrite migration. Actual inference requires a separately installed Ollama model. No API key, AWS account or cloud deployment required.


## OpenRewrite migration (preview first)

The curated fixture starts at Java 8. The local Apache-licensed core recipes change the compiler release to 21 and replace the demonstrated deprecated thread API. On JDK 21 with Maven:

```sh
mvn -f examples/migration-demo/pom.xml rewrite:dryRun
cat examples/migration-demo/target/rewrite/rewrite.patch
bash scripts/test-migration.sh
```

The script uses a disposable copy, checks the patch without modifying original input, applies the recipe there, then compiles and runs the migrated program. For a trusted Maven project, explicitly configure the reviewed recipe and run dryRun, review the patch and run tests before applying. Maven can execute project plugins; never run OpenRewrite against an untrusted uploaded repository. The dashboard and MCP tools cannot run Maven or apply edits.

## Read-only MCP server (local STDIO)

```sh
mvn -DskipTests package
java -jar target/ai-code-review-modernization-platform-0.2.0.jar --spring.profiles.active=mcp
```

Configure an MCP-compatible client to start `java` with the three arguments `-jar`, the absolute jar path, and `--spring.profiles.active=mcp`. Its `review_java_source` tool accepts a filename and Java source text and returns static findings and remediation. This profile uses standard input/output, not an exposed network server; it cannot read files, execute commands, modify repositories or access a model. Do not combine the MCP profile with AI.

## Project scope and references

- Spring AI Ollama: https://docs.spring.io/spring-ai/reference/1.1/api/chat/ollama-chat.html
- Spring AI MCP: https://docs.spring.io/spring-ai/reference/mcp/server/stdio-sse.html
- Local OpenRewrite Maven goals: https://docs.openrewrite.org/reference/rewrite-maven-plugin
- Migration recipe primitive: https://docs.openrewrite.org/recipes/maven/changepropertyvalue

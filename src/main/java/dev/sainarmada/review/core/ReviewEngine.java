package dev.sainarmada.review.core;

import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.tools.*;
import java.io.IOException;
import java.net.URI;
import java.util.*;

public final class ReviewEngine {
    public static final int MAX_FILES = 100;
    public static final int MAX_SOURCE = 250_000;
    public static final int MAX_TOTAL = 2_000_000;
    public enum Severity { HIGH, MEDIUM, LOW, INFO }
    public record Finding(String file, long line, String rule, Severity severity,
                          String category, String message, String remediation) {}
    public record Review(int files, int parseErrors, List<Finding> findings) {
        public long highCount() {
            return findings.stream().filter(f -> f.severity() == Severity.HIGH).count();
        }
    }

    public Review scan(Map<String,String> sources) throws IOException {
        if (sources == null || sources.isEmpty() || sources.size() > MAX_FILES)
            throw new IllegalArgumentException("Provide 1 to " + MAX_FILES + " Java files");
        long total = 0;
        for (var entry : sources.entrySet()) {
            String name = entry.getKey();
            if (name == null || !name.endsWith(".java") || name.length() > 512
                || name.startsWith("/") || name.contains("..") || name.contains("\\")
                || name.chars().anyMatch(Character::isISOControl))
                throw new IllegalArgumentException("Invalid relative Java filename");
            if (entry.getValue() == null || entry.getValue().length() > MAX_SOURCE)
                throw new IllegalArgumentException("Source file is missing or too large");
            total += entry.getValue().length();
            if (total > MAX_TOTAL) throw new IllegalArgumentException("Total source too large");
        }

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("JDK compiler required");
        List<Finding> result = new ArrayList<>();
        int errors = 0;
        for (var entry : new TreeMap<>(sources).entrySet()) {
            var diagnostics = new DiagnosticCollector<JavaFileObject>();
            try (var manager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
                JavaFileObject source = new SimpleJavaFileObject(
                    URI.create("string:///Source.java"), JavaFileObject.Kind.SOURCE) {
                    @Override public CharSequence getCharContent(boolean ignore) { return entry.getValue(); }
                };
                JavacTask task = (JavacTask) compiler.getTask(null, manager, diagnostics,
                    List.of("-proc:none", "-source", "21"), null, List.of(source));
                // Parse only. Never compile, execute, resolve dependencies or run annotation processors.
                var trees = Trees.instance(task);
                for (var unit : task.parse()) {
                    new Rules(entry.getKey(), unit, trees.getSourcePositions(), result).scan(unit, null);
                }
                for (var d : diagnostics.getDiagnostics()) {
                    if (d.getKind() == Diagnostic.Kind.ERROR) {
                        errors++;
                        result.add(new Finding(entry.getKey(), Math.max(1,d.getLineNumber()), "PARSE",
                            Severity.MEDIUM, "syntax", "Java source could not be fully parsed.",
                            "Fix syntax errors before relying on this review."));
                    }
                }
            }
        }
        result.sort(Comparator.comparing(Finding::file).thenComparingLong(Finding::line)
            .thenComparing(Finding::rule));
        return new Review(sources.size(), errors, List.copyOf(result));
    }

    private static final class Rules extends TreeScanner<Void,Void> {
        final String file; final CompilationUnitTree unit; final SourcePositions positions;
        final List<Finding> result;
        Rules(String file, CompilationUnitTree unit, SourcePositions positions, List<Finding> result) {
            this.file=file; this.unit=unit; this.positions=positions; this.result=result;
        }
        void add(Tree node, String rule, Severity severity, String category, String message, String fix) {
            long pos=positions.getStartPosition(unit,node);
            long line=pos<0 ? 1 : unit.getLineMap().getLineNumber(pos);
            result.add(new Finding(file,line,rule,severity,category,message,fix));
        }
        @Override public Void visitCatch(CatchTree node, Void p) {
            if(node.getBlock().getStatements().isEmpty())
                add(node,"QUALITY-001",Severity.MEDIUM,"quality","Empty catch block hides failures.",
                    "Handle or propagate the exception; log useful non-sensitive context.");
            return super.visitCatch(node,p);
        }
        @Override public Void visitBinary(BinaryTree node, Void p) {
            if ((node.getKind()==Tree.Kind.EQUAL_TO || node.getKind()==Tree.Kind.NOT_EQUAL_TO)
                    && (node.getLeftOperand().getKind()==Tree.Kind.STRING_LITERAL
                    || node.getRightOperand().getKind()==Tree.Kind.STRING_LITERAL))
                add(node,"QUALITY-002",Severity.MEDIUM,"quality","String literal compared by reference.",
                    "Use Objects.equals or String.equals for value comparison.");
            return super.visitBinary(node,p);
        }
        @Override public Void visitMethod(MethodTree node, Void p) {
            if(node.getName().contentEquals("finalize") && node.getParameters().isEmpty())
                add(node,"JAVA21-001",Severity.MEDIUM,"modernization","Finalization is deprecated for removal.",
                    "Use explicit resource lifecycle, preferably AutoCloseable and try-with-resources.");
            return super.visitMethod(node,p);
        }
        @Override public Void visitImport(ImportTree node, Void p) {
            String name=node.getQualifiedIdentifier().toString();
            if (List.of("javax.servlet.", "javax.persistence.", "javax.validation.", "javax.ws.rs.",
                            "javax.transaction.", "javax.annotation.").stream().anyMatch(name::startsWith)
                        && !name.startsWith("javax.transaction.xa.") && !name.startsWith("javax.annotation.processing."))
                add(node,"SPRING-001",Severity.MEDIUM,"modernization","Legacy Java EE namespace; review during Spring Boot 3 migration.",
                    "Confirm dependency versions, then migrate applicable packages to jakarta.*.");
            if (name.equals("java.util.Date") || name.equals("java.util.Calendar") || name.equals("java.text.SimpleDateFormat"))
                add(node,"JAVA21-002",Severity.LOW,"modernization","Legacy date/time API.",
                    "Consider java.time types and DateTimeFormatter; verify timezone semantics.");
            return super.visitImport(node,p);
        }
        @Override public Void visitVariable(VariableTree node, Void p) {
            String name=node.getName().toString().toLowerCase(Locale.ROOT);
            if(name.matches(".*(password|passwd|apikey|api_key|secret|token).*")
                && node.getInitializer() instanceof LiteralTree lit && lit.getValue() instanceof String value
                && !value.isBlank())
                add(node,"SEC-001",Severity.HIGH,"security","Potential hard-coded credential (value omitted).",
                    "Use environment-backed secret configuration; rotate if it was a real credential.");
            return super.visitVariable(node,p);
        }
        @Override public Void visitMethodInvocation(MethodInvocationTree node, Void p) {
            String select=node.getMethodSelect().toString();
            if((select.equals("MessageDigest.getInstance") || select.equals("java.security.MessageDigest.getInstance"))
                && !node.getArguments().isEmpty() && node.getArguments().getFirst() instanceof LiteralTree lit
                && lit.getValue() instanceof String algo && Set.of("MD5","SHA1","SHA-1").contains(algo.toUpperCase(Locale.ROOT)))
                add(node,"SEC-002",Severity.HIGH,"security","Potential weak digest choice.",
                    "For security-sensitive hashing use an appropriate modern algorithm; for passwords use a password KDF.");
            if(select.equals("System.out.println") || select.equals("System.err.println"))
                add(node,"QUALITY-003",Severity.LOW,"quality","Direct console output.",
                    "For application code prefer structured logging with sensitive-data filtering.");
            if(select.equals("Runtime.getRuntime().exec"))
                add(node,"SEC-003",Severity.MEDIUM,"security","Process execution requires input validation review.",
                    "Avoid shell interpretation, allowlist commands and arguments; do not pass untrusted input.");
            if ((select.endsWith(".executeQuery") || select.endsWith(".executeUpdate") || select.endsWith(".execute"))
                && !node.getArguments().isEmpty() && node.getArguments().getFirst().getKind()==Tree.Kind.PLUS)
                add(node,"SEC-004",Severity.HIGH,"security","Potential SQL construction with string concatenation.",
                    "Use a parameterized PreparedStatement; test inputs containing punctuation.");
            if ((select.equals("Cipher.getInstance") || select.equals("javax.crypto.Cipher.getInstance"))
                && !node.getArguments().isEmpty() && node.getArguments().getFirst() instanceof LiteralTree lit
                && lit.getValue() instanceof String algo && algo.toUpperCase(Locale.ROOT).contains("/ECB/"))
                add(node,"SEC-005",Severity.HIGH,"security","Potential insecure ECB cipher mode.",
                    "Review authenticated encryption requirements and use a suitable AEAD mode.");
            if (select.equals("Thread.currentThread().getId"))
                add(node,"JAVA21-003",Severity.LOW,"modernization","Deprecated Thread.getId() call.",
                    "For a Java 21 target, consider Thread.threadId() and verify thread identity behavior.");
            return super.visitMethodInvocation(node,p);
        }
    }
}

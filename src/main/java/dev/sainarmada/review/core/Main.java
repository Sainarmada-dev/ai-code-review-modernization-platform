package dev.sainarmada.review.core;

import java.nio.file.*;
import java.util.*;

public final class Main {
    public static void main(String[] args) throws Exception {
        if(args.length < 1 || args.length > 2 || (args.length == 2 && !args[1].equals("--fail-on-high"))) {
            System.err.println("Usage: Main <source directory> [--fail-on-high]");
            System.exit(2);
        }
        Path root=Path.of(args[0]).toRealPath();
        if(!Files.isDirectory(root)) throw new IllegalArgumentException("Expected source directory");
        Map<String,String> files=new TreeMap<>();
        long bytes=0;
        try(var paths=Files.walk(root)) {
            for(var it=paths.iterator();it.hasNext();) {
                Path p=it.next();
                if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) || !p.toString().endsWith(".java")) continue;
                Path relative=root.relativize(p);
                boolean excluded=false;
                for(Path part:relative) if(Set.of(".git","target","build","node_modules").contains(part.toString())) excluded=true;
                if(excluded) continue;
                long size=Files.size(p);
                bytes+=size;
                if(files.size()>=ReviewEngine.MAX_FILES || size>ReviewEngine.MAX_SOURCE || bytes>ReviewEngine.MAX_TOTAL)
                    throw new IllegalArgumentException("Scan limit exceeded");
                files.put(relative.toString().replace(java.io.File.separatorChar,'/'),Files.readString(p));
            }
        }
        var report=new ReviewEngine().scan(files);
        System.out.printf("Files: %d | Findings: %d | Parse errors: %d | High: %d%n",
            report.files(),report.findings().size(),report.parseErrors(),report.highCount());
        for(var f:report.findings())
            System.out.printf("%s:%d [%s %s] %s%n  Fix: %s%n",f.file(),f.line(),
                f.severity(),f.rule(),f.message(),f.remediation());
        if(report.parseErrors()>0 || (args.length==2 && report.highCount()>0)) System.exit(1);
    }
}

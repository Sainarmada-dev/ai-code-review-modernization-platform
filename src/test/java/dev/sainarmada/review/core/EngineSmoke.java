package dev.sainarmada.review.core;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
public final class EngineSmoke {
    public static void main(String[] args) throws Exception {
        var engine=new ReviewEngine();
        var bad=engine.scan(Map.of("Bad.java","""
            import java.util.Date;
            import javax.persistence.Entity;
            import java.security.MessageDigest;
            class Bad {
              String password = "fictional-demo";
              boolean same(String s) { return s == "yes"; }
              void work() { try { throw new Exception(); } catch(Exception ignored) {} }
              void hash() throws Exception { MessageDigest.getInstance("MD5"); }
              protected void finalize() {}
            }
            """));
        var ids=bad.findings().stream().map(ReviewEngine.Finding::rule).collect(Collectors.toSet());
        if(!ids.equals(Set.of("JAVA21-002","SPRING-001","SEC-001","QUALITY-002","QUALITY-001","SEC-002","JAVA21-001")))
             throw new AssertionError(ids);
        if(bad.highCount()!=2 || bad.parseErrors()!=0 || bad.toString().contains("fictional-demo"))
             throw new AssertionError("Expected two high findings and no leaked secret");
        if(!engine.scan(Map.of("Good.java","class Good { boolean same(String s) { return \"yes\".equals(s); } }")).findings().isEmpty())
             throw new AssertionError("Unexpected false positive");
        if(engine.scan(Map.of("Broken.java","class Broken { void bad( {")).parseErrors()==0)
             throw new AssertionError("Missing syntax error");
        try { engine.scan(Map.of("../Bad.java","class Bad {}")); throw new AssertionError("Accepted invalid path"); }
        catch(IllegalArgumentException expected) {}
        System.out.println("All core smoke tests passed.");
    }
}

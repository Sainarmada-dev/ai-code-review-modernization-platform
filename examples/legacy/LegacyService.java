import java.util.Date;
import java.security.MessageDigest;
class LegacyService {
    private String apiKey = "fictional-demo-not-a-real-key";
    boolean enabled(String status) { return status == "ACTIVE"; }
    void calculate() {
        try { throw new IllegalStateException(); } catch (Exception ignored) { }
    }
    void digest() throws Exception { MessageDigest.getInstance("MD5"); }
}

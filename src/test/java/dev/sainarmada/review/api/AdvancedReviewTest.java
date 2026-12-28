package dev.sainarmada.review.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.sainarmada.review.core.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdvancedReviewTest {
    @Test void advancedRulesAndPriority() throws Exception {
        var review = new ReviewEngine().scan(Map.of("Demo.java", """
            class Demo {
              void work(java.sql.Statement s, String input) throws Exception {
                s.executeQuery("select * from t where id=" + input);
                javax.crypto.Cipher.getInstance("AES/ECB/PKCS5Padding");
                Thread.currentThread().getId();
              }
            }
            """));
        var plan=RemediationPlan.from(review);
        assertEquals("FAIL",plan.gate());
        assertEquals(2L,plan.severityCounts().get(ReviewEngine.Severity.HIGH));
        assertEquals("SEC-004",plan.tasks().getFirst().rule());
        assertTrue(plan.tasks().stream().anyMatch(t->t.rule().equals("JAVA21-003")));
    }

    @SuppressWarnings("unchecked")
    @Test void modelOutputValidatedAndNoSourceSent() throws Exception {
        var report=new ReviewEngine().scan(Map.of("private/Secret.java", "class Demo { String password = \"private-value\"; }"));
        ChatModel model=mock(ChatModel.class);
        ObjectProvider<ChatModel> provider=mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(model);
        when(model.call(anyString())).thenReturn("""
            {"actions":[{"rule":"FAKE","recommendation":"wrong","verification":"wrong"},
            {"rule":"SEC-001","recommendation":"Use secret storage","verification":"Check config"}]}
            """);
        var advisor=new OllamaAdvisor(new ObjectMapper(),provider,true);
        var advice=advisor.advise(report,true);
        assertEquals("advisory",advice.status());
        assertEquals(1,advice.actions().size());
        verify(model).call(argThat((String s)-> !s.contains("private-value") && !s.contains("Secret.java")));
        when(model.call(anyString())).thenReturn("not JSON");
        assertEquals("unavailable",advisor.advise(report,true).status());
        when(model.call(anyString())).thenThrow(new IllegalStateException("offline"));
        assertEquals("unavailable",advisor.advise(report,true).status());
        assertEquals("disabled",advisor.advise(report,false).status());
    }

    @Test void mcpToolIsReadOnlyAndUsesSameEngine() throws Exception {
        var tools = new ReviewMcpTools.Tools(new ReviewEngine());
        var result=tools.review("Demo.java","class Demo { boolean check(String s) { return s == \"x\"; } }");
        assertEquals("QUALITY-002",result.review().findings().getFirst().rule());
        assertEquals("PASS",result.plan().gate());
        assertThrows(IllegalArgumentException.class,()->tools.review("../Demo.java","class Demo {}"));
    }
}

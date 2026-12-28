package dev.sainarmada.review.api;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ReviewControllerTest {
    @Autowired MockMvc mvc;
    @Test void reviewFindsStringComparisonWithoutAI() throws Exception {
        mvc.perform(post("/api/v1/review").contentType("application/json").content("""
            {"files":{"Demo.java":"class Demo { boolean ok(String s) { return s == \\"x\\"; } }"},"ai":false}
            """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.review.findings[0].rule").value("QUALITY-002"))
            .andExpect(jsonPath("$.advice.status").value("disabled"));
    }
    @Test void rejectsEmptyInput() throws Exception {
        mvc.perform(post("/api/v1/review").contentType("application/json").content("{\"files\":{}}"))
            .andExpect(status().isBadRequest());
    }
}

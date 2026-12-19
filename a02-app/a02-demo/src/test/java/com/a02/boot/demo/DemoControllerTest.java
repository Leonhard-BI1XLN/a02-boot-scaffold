package com.a02.boot.demo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 示例接口集成测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
class DemoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void helloReturnsUnifiedResponse() throws Exception {
        mockMvc.perform(get("/demo/hello").param("name", "A02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.message").value("Hello, A02"));
    }

    @Test
    void createUserMasksSensitiveFields() throws Exception {
        String body = """
                {
                  "username": "alice",
                  "mobile": "13800138000",
                  "email": "alice@example.com"
                }
                """;

        mockMvc.perform(post("/demo/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.mobile").value("138****8000"))
                .andExpect(jsonPath("$.data.email").value("a***@example.com"));
    }

    @Test
    void invalidEmailReturnsBadRequest() throws Exception {
        String body = """
                {
                  "username": "alice",
                  "email": "not-an-email"
                }
                """;

        mockMvc.perform(post("/demo/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{\"username\":", "{\"username\":{}}"})
    void unreadableUserBodyReturnsBadRequest(String body) throws Exception {
        mockMvc.perform(post("/demo/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求参数错误"))
                .andExpect(jsonPath("$.data").isEmpty());
    }
}

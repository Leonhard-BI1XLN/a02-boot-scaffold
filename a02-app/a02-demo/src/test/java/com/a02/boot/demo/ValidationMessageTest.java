package com.a02.boot.demo;

import com.a02.boot.demo.controller.DemoController;
import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindException;
import org.springframework.validation.Validator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TODO
 */
public class ValidationMessageTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void requestBodyShowsCrossFieldMessage() throws Exception {
        // 仅在本测试中增加二选一约束，不改示例接口的业务规则。
        Validator contact = Validator.forInstanceOf(DemoController.CreateUserRequest.class, (user, errors) -> {
            if (user.getMobile() == null && user.getEmail() == null) {
                errors.reject("contact.required", "手机号和邮箱至少填写一项");
            }
        });
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new DemoController())
                .setControllerAdvice(handler)
                .setValidator(contact)
                .build();

        mvc.perform(post("/demo/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("手机号和邮箱至少填写一项"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void bindingShowsGlobalMessageWhenNoFieldFailed() {
        BindException ex = new BindException(new DemoController.CreateUserRequest(), "user");
        ex.reject("contact.required", "手机号和邮箱至少填写一项");

        var response = handler.handleBindException(ex);
        assertEquals(400, response.getCode());
        assertEquals("手机号和邮箱至少填写一项", response.getMessage());
    }

    @Test
    void fieldMessageStillTakesPriorityEvenWhenRegisteredLast() {
        BindException ex = new BindException(new DemoController.CreateUserRequest(), "user");
        ex.reject("contact.required", "手机号和邮箱至少填写一项");
        ex.rejectValue("username", "username.required", "请填写用户名");

        assertEquals("请填写用户名", handler.handleBindException(ex).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankFieldMessageDoesNotHideGlobalMessage(String message) {
        BindException ex = new BindException(new DemoController.CreateUserRequest(), "user");
        ex.rejectValue("username", "username.required", message);
        ex.reject("contact.required", "手机号和邮箱至少填写一项");

        assertEquals("手机号和邮箱至少填写一项", handler.handleBindException(ex).getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void blankMessageUsesOriginalFallback(String message) {
        BindException ex = new BindException(new DemoController.CreateUserRequest(), "user");
        ex.rejectValue("username", "username.required", message);

        assertEquals("参数绑定失败", handler.handleBindException(ex).getMessage());
    }
}

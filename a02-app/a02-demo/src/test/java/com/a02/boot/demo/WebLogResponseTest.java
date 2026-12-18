package com.a02.boot.demo;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.aspect.LogAspect;
import com.a02.boot.framework.web.log.entity.ApiLog;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebLogResponseTest {

    private final List<ApiLog> events = new ArrayList<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(LogAspect.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private Endpoint endpoint;

    @BeforeEach
    void setUp() {
        AspectJProxyFactory proxy = new AspectJProxyFactory(new Endpoint());
        proxy.addAspect(new LogAspect(new ObjectMapper(),
                event -> events.add(((WebLogEvent) event).getApiLog())));
        endpoint = proxy.getProxy();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void detach() {
        logger.detachAppender(logs);
        logs.stop();
    }

    @Test
    void returnedConflictIsNotLoggedAsSuccessOrCopiedIntoTheError() {
        ApiResponse<Void> conflict = ApiResponse.failed(ResponseEnum.CONFLICT.getCode(), "order-42");
        assertThat(endpoint.noBody(conflict)).isSameAs(conflict);
        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.getStatus()).isEqualTo(1);
            assertThat(event.getResponse()).isEmpty();
            assertThat(event.getErrorMsg()).isEqualTo("ApiResponse code=409");
        });
        assertThat(logs.list).singleElement().satisfies(entry -> {
            assertThat(entry.getLevel()).isEqualTo(Level.WARN);
            assertThat(entry.getFormattedMessage()).contains("code=409").doesNotContain("order-42");
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 499, 500, 599})
    void keepsTheConfiguredResponseAndMarksBothErrorRanges(int code) {
        ApiResponse<Void> result = ApiResponse.failed(code, "sample");
        assertThat(endpoint.withBody(result)).isSameAs(result);
        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.getStatus()).isEqualTo(1);
            assertThat(event.getResponse()).contains("sample");
            assertThat(event.getErrorMsg()).isEqualTo("ApiResponse code=" + code);
        });
    }

    @Test
    void ignoresCustomCodesUnrelatedObjectsAndNull() {
        for (Object value : new Object[]{ApiResponse.success(), ApiResponse.restResult(null, 399, "redirect"),
                ApiResponse.restResult(null, 600, "custom"), Map.of("code", 500), null}) {
            assertThat(endpoint.noBody(value)).isSameAs(value);
        }
        assertThat(events).hasSize(5).allSatisfy(event -> {
            assertThat(event.getStatus()).isZero();
            assertThat(event.getErrorMsg()).isNull();
        });
    }

    @Test
    void thrownExceptionStillPropagatesOnce() {
        IllegalStateException failure = new IllegalStateException("retry");
        assertThatThrownBy(() -> endpoint.fail(failure)).isSameAs(failure);
        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.getStatus()).isEqualTo(1);
            assertThat(event.getErrorMsg()).contains("retry");
        });
        assertThat(logs.list).singleElement().extracting(ILoggingEvent::getLevel).isEqualTo(Level.ERROR);
    }

    static class Endpoint {
        @WebLog(isSaveRequestData = false, isSaveResponseData = false)
        public Object noBody(Object result) {
            return result;
        }

        @WebLog(isSaveRequestData = false)
        public Object withBody(Object result) {
            return result;
        }

        @WebLog(isSaveRequestData = false)
        public void fail(RuntimeException error) {
            throw error;
        }
    }
}

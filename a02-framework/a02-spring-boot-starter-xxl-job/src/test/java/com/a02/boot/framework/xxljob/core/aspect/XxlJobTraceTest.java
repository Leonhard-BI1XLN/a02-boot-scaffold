package com.a02.boot.framework.xxljob.core.aspect;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.Map;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 *
 */
public class XxlJobTraceTest {

    private final Map<String, String> original = MDC.getCopyOfContextMap();
    private final Logger logger = (Logger) LoggerFactory.getLogger(XxlJobLogAspect.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>() {
        @Override
        protected void append(ILoggingEvent event) {
            // Logback 延迟读取 MDC，需在任务退出前保存快照。
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    };

    @BeforeEach
    void capture() {
        MDC.remove(TRACE_ID);
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void restore() {
        logger.detachAppender(logs);
        logs.stop();
        if (original == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(original);
        }
    }

    @Test
    void successiveRunsUseDistinctIdsMatchingTheirLogMessages() {
        Task task = new Task();
        Task proxy = proxyFor(task);
        proxy.execute();
        String first = task.seen;
        assertThat(first).matches("[0-9a-f]{32}");
        assertThat(MDC.get(TRACE_ID)).isNull();
        assertThat(logs.list).hasSize(2).allSatisfy(event -> {
            assertThat(event.getMDCPropertyMap()).containsEntry(TRACE_ID, first);
            assertThat(event.getFormattedMessage()).contains(first);
        });

        proxy.execute();
        assertThat(task.seen).isNotBlank().isNotEqualTo(first);
        assertThat(MDC.get(TRACE_ID)).isNull();
    }

    @Test
    void failureRestoresCallerAndPropagatesOriginalException() {
        MDC.put(TRACE_ID, "caller");
        MDC.put("tenant", "test");
        Task task = new Task();
        var failure = new IllegalStateException("test failure");
        task.action = () -> {
            throw failure;
        };

        assertThatThrownBy(proxyFor(task)::execute).isSameAs(failure);
        assertThat(task.seen).isNotBlank().isNotEqualTo("caller");
        assertThat(logs.list.get(logs.list.size() - 1).getMDCPropertyMap())
                .containsEntry(TRACE_ID, task.seen).containsEntry("tenant", "test");
        assertThat(MDC.get(TRACE_ID)).isEqualTo("caller");
        assertThat(MDC.get("tenant")).isEqualTo("test");
    }

    @Test
    void nestedJobRestoresOuterId() {
        Task outer = new Task();
        Task inner = new Task();
        outer.action = () -> {
            proxyFor(inner).execute();
            assertThat(inner.seen).isNotBlank().isNotEqualTo(outer.seen);
            assertThat(MDC.get(TRACE_ID)).isEqualTo(outer.seen);
        };

        proxyFor(outer).execute();
        assertThat(MDC.get(TRACE_ID)).isNull();
    }

    private static Task proxyFor(Task target) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new XxlJobLogAspect());
        return factory.getProxy();
    }

    static class Task {
        String seen;
        Runnable action = () -> {
        };

        @XxlJob("traceTest")
        public void execute() {
            seen = MDC.get(TRACE_ID);
            action.run();
        }
    }
}

package com.a02.boot.framework.xxljob.core.aspect;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import com.xxl.job.core.handler.impl.MethodJobHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XxlJobLogAspectTest {
    private final Logger logger = (Logger) LoggerFactory.getLogger(XxlJobLogAspect.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();
    private final XxlJobContext previous = XxlJobContext.getXxlJobContext();
    private final XxlJobContext context = new XxlJobContext(1L, "batch", null, 0, 1);
    private final SampleJob target = new SampleJob();
    private SampleJob job;

    @BeforeEach
    void setUp() {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new XxlJobLogAspect());
        job = factory.getProxy();
        events.start();
        logger.addAppender(events);
        XxlJobContext.setXxlJobContext(context);
    }

    @AfterEach
    void cleanUp() {
        XxlJobContext.setXxlJobContext(previous);
        logger.detachAppender(events);
        events.stop();
    }

    @ParameterizedTest
    @ValueSource(ints = {XxlJobContext.HANDLE_CODE_FAIL, XxlJobContext.HANDLE_CODE_TIMEOUT})
    void reportsExplicitFailureEvenWhenHandlerReturnsNormally(int code) throws Exception {
        target.timeout = code == XxlJobContext.HANDLE_CODE_TIMEOUT;
        new MethodJobHandler(job, SampleJob.class.getMethod("report"), null, null).execute();
        assertEquals(code, context.getHandleCode());
        assertEquals("batch incomplete", context.getHandleMsg());
        assertTrue(logged(Level.ERROR, "任务失败", "batchJob", String.valueOf(code)));
        assertFalse(logged(Level.INFO, "任务完成"));
    }

    @Test
    void serializationFailureDoesNotTurnASuccessfulJobIntoAnException() {
        target.result = new BrokenResult();
        assertSame(target.result, job.returnValue());
        assertEquals(XxlJobContext.HANDLE_CODE_SUCCESS, context.getHandleCode());
        assertTrue(logged(Level.WARN, "resultJob", "序列化"));
        assertTrue(logged(Level.INFO, "任务完成"));
        assertFalse(logged(Level.ERROR, "任务异常"));
    }

    @Test
    void keepsNormalOutputWithoutSchedulerContext() {
        XxlJobContext.setXxlJobContext(null);
        assertEquals("ok", job.returnValue());
        assertTrue(logged(Level.INFO, "任务完成", "resultJob", "\"ok\""));
    }

    @Test
    void propagatesTheOriginalBusinessException() {
        assertSame(target.error, assertThrows(IllegalStateException.class, job::fail));
        assertTrue(logged(Level.ERROR, "任务异常", "job interrupted"));
        assertFalse(logged(Level.INFO, "任务完成"));
    }

    private boolean logged(Level level, String... parts) {
        return events.list.stream().anyMatch(event -> event.getLevel() == level &&
                Arrays.stream(parts).allMatch(event.getFormattedMessage()::contains));
    }

    public static class SampleJob {
        private boolean timeout;
        private Object result = "ok";
        private final IllegalStateException error = new IllegalStateException("job interrupted");

        @XxlJob("batchJob")
        public void report() {
            if (timeout) {
                XxlJobHelper.handleTimeout("batch incomplete");
            } else {
                XxlJobHelper.handleFail("batch incomplete");
            }
        }

        @XxlJob("resultJob")
        public Object returnValue() {
            return result;
        }

        @XxlJob("throwingJob")
        public void fail() {
            throw error;
        }
    }

    public static class BrokenResult {
        public String getValue() {
            throw new IllegalStateException("not available outside transaction");
        }
    }
}

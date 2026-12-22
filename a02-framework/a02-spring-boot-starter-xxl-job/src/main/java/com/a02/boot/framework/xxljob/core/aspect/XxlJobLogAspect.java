package com.a02.boot.framework.xxljob.core.aspect;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.lang.UUID;
import com.a02.boot.framework.xxljob.core.domain.JobLog;
import com.alibaba.fastjson2.JSONObject;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;

/**
 * XXL-Job 定时任务日志切面
 *
 * @author a02-boot
 */
@Aspect
@Component
@Order(1)
@RequiredArgsConstructor
public class XxlJobLogAspect {
    private static final Logger log = LoggerFactory.getLogger(XxlJobLogAspect.class);

    @Around("@annotation(xxlJob)")
    public Object around(ProceedingJoinPoint joinPoint, XxlJob xxlJob) throws Throwable {
        // 生成 traceId
        String traceId = UUID.fastUUID().toString(true);

        // 获取任务名称
        String jobName = xxlJob.value();

        // 获取任务参数
        String jobParam = XxlJobHelper.getJobParam();

        JobLog jobLog = new JobLog();
        jobLog.setUniqueId(UUID.fastUUID().toString());
        jobLog.setTraceId(traceId);
        jobLog.setStartTime(LocalDateTime.now());
        jobLog.setJobName(jobName);
        jobLog.setJobParam(jobParam);
        
        String previousTraceId = MDC.get(TRACE_ID);
        try {
            MDC.put(TRACE_ID, traceId);
            log.info("[XxlJobLog] 任务开始 | traceId: {} | 任务名称: {} | 任务参数: {}",
                    traceId, jobName, jobParam);

            // 执行目标方法
            Object result = joinPoint.proceed();

            jobLog.setEndTime(LocalDateTime.now());
            long costTime = Duration.between(jobLog.getStartTime(), jobLog.getEndTime()).toMillis();

            // handleFail / handleTimeout 会更新调度上下文，任务方法仍可正常返回。
            XxlJobContext context = XxlJobContext.getXxlJobContext();
            if (context != null && context.getHandleCode() != XxlJobContext.HANDLE_CODE_SUCCESS) {
                jobLog.setFlag(false);
                jobLog.setErrorMsg(context.getHandleMsg());
                log.error("[XxlJobLog] 任务失败 | traceId: {} | 任务名称: {} | 耗时: {}ms | 结果码: {}",
                        traceId, jobName, costTime, context.getHandleCode());
                return result;
            }

            jobLog.setFlag(true);
            String resultStr = formatResult(result, traceId, jobName);
            jobLog.setResult(resultStr);

            log.info("[XxlJobLog] 任务完成 | traceId: {} | 任务名称: {} | 耗时: {}ms | 执行结果: {}",
                    traceId, jobName, costTime, resultStr);

            return result;
        } catch (Throwable e) {
            // 记录异常
            jobLog.setFlag(false);
            jobLog.setEndTime(LocalDateTime.now());
            jobLog.setErrorMsg(ExceptionUtil.getMessage(e));
            long costTime = Duration.between(jobLog.getStartTime(), jobLog.getEndTime()).toMillis();

            log.error("[XxlJobLog] 任务异常 | traceId: {} | 任务名称: {} | 耗时: {}ms | 异常信息: {}",
                    traceId, jobName, costTime, jobLog.getErrorMsg());

            throw e;
        } finally {
            // 调度线程可能复用，嵌套调用时还需恢复外层任务的标识。
            if (previousTraceId == null) {
                MDC.remove(TRACE_ID);
            } else {
                MDC.put(TRACE_ID, previousTraceId);
            }
        }
    }

    private String formatResult(Object result, String traceId, String jobName) {
        try {
            return JSONObject.toJSONString(result);
        } catch (RuntimeException e) {
            // 日志格式化失败不应让调度器重试已执行的业务。
            log.warn("[XxlJobLog] 返回值序列化失败 | traceId: {} | 任务名称: {} | 异常类型: {}",
                    traceId, jobName, e.getClass().getName());
            return "[无法序列化]";
        }
    }
}


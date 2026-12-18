package com.a02.boot.framework.web.log.entity;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * API 日志实体
 */
@Data
public class ApiLog implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 追踪编号
     */
    private String traceId;
    /**
     * 唯一标识
     */
    private String uniqueId;
    /**
     * 标题
     */
    private String title;
    /**
     * URI
     */
    private String url;
    /**
     * HTTP请求类型
     */
    private String httpMethod;
    /**
     * 方法
     */
    private String method;
    /**
     * IP地址
     */
    private String ip;
    /**
     * 请求参数
     */
    private String request;
    /**
     * 响应结果
     */
    private String response;
    /**
     * 请求状态（0 正常，1 抛出异常或直接返回业务码为 400 到 599 的 ApiResponse）
     */
    private Integer status;
    /**
     * 异常信息或 ApiResponse 失败业务码
     */
    private String errorMsg;
    /**
     * 消耗时间（毫秒）
     */
    private Long costTime;
    /**
     * 开始时间
     */
    private Long startTime;
    /**
     * 结束时间
     */
    private Long endTime;
    /**
     * 操作人
     */
    private Long operator;
    /**
     * 操作人类型
     */
    private String operatorType;
    /**
     * 业务类型
     */
    private String businessType;
}

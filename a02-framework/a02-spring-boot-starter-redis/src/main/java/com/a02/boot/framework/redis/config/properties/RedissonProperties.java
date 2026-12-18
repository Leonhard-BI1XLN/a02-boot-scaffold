package com.a02.boot.framework.redis.config.properties;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.redisson.config.ReadMode;
import org.redisson.config.SubscriptionMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Redis 模块配置。
 * <p>
 * 连接信息、连接池等仍使用 Spring Boot 标准配置 {@code spring.data.redis.*}；
 * 需要更细粒度的 Redisson 配置（集群、哨兵、线程池等）时，通过
 * {@code spring.redis.redisson.file} 指定 Redisson 原生配置文件。
 */
@Data
@ConfigurationProperties(prefix = "redisson")
public class RedissonProperties {

    /**
     * redis缓存key前缀
     */
    private String keyPrefix;

    /**
     * 线程池数量,默认值 = 当前处理核数量 * 2
     */
    private int threads = Runtime.getRuntime().availableProcessors() * 2;

    /**
     * Netty线程池数量,默认值 = 当前处理核数量 * 2
     */
    private int nettyThreads = Runtime.getRuntime().availableProcessors() * 2;

    /**
     * 单机服务配置
     */
    private SingleServerConfig singleServerConfig;

    /**
     * 集群服务配置
     */
    private ClusterServersConfig clusterServersConfig;

    /**
     * Redisson 单机服务配置。
     */
    @Data
    @NoArgsConstructor
    public static class SingleServerConfig {

        /**
         * 客户端名称
         */
        private String clientName;

        /**
         * 最小空闲连接数
         */
        private Integer connectionMinimumIdleSize;

        /**
         * 连接池大小
         */
        private Integer connectionPoolSize;

        /**
         * 连接空闲超时，单位：毫秒
         */
        private Integer idleConnectionTimeout;

        /**
         * 命令等待超时，单位：毫秒
         */
        private Integer timeout;

        /**
         * 发布和订阅连接池大小
         */
        private Integer subscriptionConnectionPoolSize;

    }

    /**
     * Redisson 集群服务配置。
     */
    @Data
    @NoArgsConstructor
    public static class ClusterServersConfig {

        /**
         * 客户端名称
         */
        private String clientName;

        /**
         * master最小空闲连接数
         */
        private Integer masterConnectionMinimumIdleSize;

        /**
         * master连接池大小
         */
        private Integer masterConnectionPoolSize;

        /**
         * slave最小空闲连接数
         */
        private Integer slaveConnectionMinimumIdleSize;

        /**
         * slave连接池大小
         */
        private Integer slaveConnectionPoolSize;

        /**
         * 连接空闲超时，单位：毫秒
         */
        private Integer idleConnectionTimeout;

        /**
         * 命令等待超时，单位：毫秒
         */
        private Integer timeout;

        /**
         * 发布和订阅连接池大小
         */
        private Integer subscriptionConnectionPoolSize;

        /**
         * 读取模式
         */
        private ReadMode readMode;

        /**
         * 订阅模式
         */
        private SubscriptionMode subscriptionMode;
    }

}

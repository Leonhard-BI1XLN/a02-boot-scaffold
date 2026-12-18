package com.a02.boot.framework.redis.config;

import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import org.junit.jupiter.api.Test;
import org.redisson.config.Config;
import org.redisson.config.ConfigSupport;
import org.redisson.config.ReadMode;
import org.redisson.config.SubscriptionMode;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 *
 */
public class RedisAutoConfigurationTest {

    private void apply(Config config, Map<String, String> settings) {
        var binder = new Binder(new MapConfigurationPropertySource(settings));
        var properties = binder.bind("redisson", RedissonProperties.class).get();
        new RedisAutoConfiguration().redissonCustomizer(properties).customize(config);
    }

    @Test
    void singleMinimumIdleAloneLeavesAValidPool() {
        var config = new Config();
        var server = config.useSingleServer();
        int poolSize = server.getConnectionPoolSize();

        apply(config, Map.of("redisson.single-server-config.connection-minimum-idle-size", "1"));

        assertEquals(1, server.getConnectionMinimumIdleSize());
        assertSame(server, ConfigSupport.getConfig(config));
        assertEquals(poolSize, server.getConnectionPoolSize());
    }

    @Test
    void singleTimeoutPreservesExistingSettings() {
        var config = new Config();
        var server = config.useSingleServer().setClientName("orders")
                .setConnectionPoolSize(48).setConnectionMinimumIdleSize(4)
                .setIdleConnectionTimeout(9000).setSubscriptionConnectionPoolSize(32);

        apply(config, Map.of("redisson.single-server-config.timeout", "2300"));

        assertEquals(2300, server.getTimeout());
        assertEquals("orders", server.getClientName());
        assertEquals(48, server.getConnectionPoolSize());
        assertEquals(4, server.getConnectionMinimumIdleSize());
        assertEquals(9000, server.getIdleConnectionTimeout());
        assertEquals(32, server.getSubscriptionConnectionPoolSize());
    }

    @Test
    void clusterNamePreservesPoolSizesAndModes() {
        var config = new Config();
        var cluster = config.useClusterServers().setMasterConnectionPoolSize(41)
                .setSlaveConnectionPoolSize(42).setSubscriptionConnectionPoolSize(43)
                .setMasterConnectionMinimumIdleSize(5).setSlaveConnectionMinimumIdleSize(6)
                .setReadMode(ReadMode.MASTER_SLAVE).setSubscriptionMode(SubscriptionMode.SLAVE)
                .setTimeout(4200).setIdleConnectionTimeout(8300);

        apply(config, Map.of("redisson.cluster-servers-config.client-name", "reports"));

        assertEquals("reports", cluster.getClientName());
        assertEquals(41, cluster.getMasterConnectionPoolSize());
        assertEquals(42, cluster.getSlaveConnectionPoolSize());
        assertEquals(43, cluster.getSubscriptionConnectionPoolSize());
        assertEquals(5, cluster.getMasterConnectionMinimumIdleSize());
        assertEquals(6, cluster.getSlaveConnectionMinimumIdleSize());
        assertEquals(ReadMode.MASTER_SLAVE, cluster.getReadMode());
        assertEquals(SubscriptionMode.SLAVE, cluster.getSubscriptionMode());
        assertEquals(4200, cluster.getTimeout());
        assertEquals(8300, cluster.getIdleConnectionTimeout());
    }

    @Test
    void explicitZeroAndModesAreApplied() {
        var config = new Config();
        var cluster = config.useClusterServers().setMasterConnectionMinimumIdleSize(7)
                .setReadMode(ReadMode.SLAVE).setSubscriptionMode(SubscriptionMode.SLAVE);

        apply(config, Map.of(
                "redisson.cluster-servers-config.master-connection-minimum-idle-size", "0",
                "redisson.cluster-servers-config.read-mode", "MASTER",
                "redisson.cluster-servers-config.subscription-mode", "MASTER"));

        assertEquals(0, cluster.getMasterConnectionMinimumIdleSize());
        assertEquals(ReadMode.MASTER, cluster.getReadMode());
        assertEquals(SubscriptionMode.MASTER, cluster.getSubscriptionMode());
    }

    @Test
    void invalidExplicitPoolSizeStillFailsValidation() {
        var config = new Config();
        apply(config, Map.of(
                "redisson.single-server-config.connection-minimum-idle-size", "8",
                "redisson.single-server-config.connection-pool-size", "4"));

        assertThrows(IllegalArgumentException.class, () -> ConfigSupport.getConfig(config));
    }
}

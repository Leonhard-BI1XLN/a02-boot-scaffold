package com.a02.boot.demo;

import com.a02.boot.module.shipping.ShippingCalculator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * 示例服务启动类
 *
 * @author a02-boot
 */
@SpringBootApplication
@Import(ShippingCalculator.class)
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }
}

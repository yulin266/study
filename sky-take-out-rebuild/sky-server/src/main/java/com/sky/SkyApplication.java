package com.sky;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 启动类。@SpringBootApplication 是三个注解的组合：
 * 1. @SpringBootConfiguration —— 声明这是配置类；
 * 2. @EnableAutoConfiguration —— 按依赖自动装配（看到 MyBatis 就配 MyBatis）；
 * 3. @ComponentScan —— 扫描本包及子包下的 @Component / @Service / @RestController。
 *
 * 所以它必须放 com.sky 根位置，放 com.sky.server 下面就扫不到 com.sky.controller。
 */
@SpringBootApplication
@Slf4j
public class SkyApplication {

    public static void main(String[] args) {
        SpringApplication.run(SkyApplication.class, args);
        log.info("server started");
    }
}
package com.sky;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 启动类。
 * <p>
 * @SpringBootApplication 是三个注解的组合：
 * 1. @SpringBootConfiguration —— 声明这是配置类；
 * 2. @EnableAutoConfiguration —— 让 Spring Boot 根据依赖自动装配（看到 MyBatis 就配 MyBatis）；
 * 3. @ComponentScan —— 扫描本包及子包下的 @Component/@Service/@RestController 等。
 * <p>
 * 因此启动类必须放在 com.sky 的根位置，否则扫不到 controller、service。
 */
@SpringBootApplication
@EnableScheduling
@Slf4j
public class SkyApplication {

    public static void main(String[] args) {
        SpringApplication.run(SkyApplication.class, args);
        log.info("server started");
    }
}

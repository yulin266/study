package com.sky.service.impl;

import com.sky.service.ShopStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis 实现：营业状态存到 Redis 的 SHOP_STATUS 键里。
 * 启动时加 --spring.profiles.active=redis 即可启用。
 */
@Service
@Profile("redis")
@Slf4j
@RequiredArgsConstructor
public class RedisShopStatusServiceImpl implements ShopStatusService {

    private static final String SHOP_STATUS_KEY = "SHOP_STATUS";

    private final StringRedisTemplate redisTemplate;

    @Override
    public Integer getStatus() {
        String value = redisTemplate.opsForValue().get(SHOP_STATUS_KEY);
        return value == null ? 0 : Integer.valueOf(value);
    }

    @Override
    public void setStatus(Integer status) {
        redisTemplate.opsForValue().set(SHOP_STATUS_KEY, String.valueOf(status));
        log.info("营业状态已写入 Redis：{}", status);
    }
}

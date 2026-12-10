package com.sky.service.impl;

import com.sky.service.ShopStatusService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 默认实现：营业状态放在 JVM 内存里。
 * 优点：不需要安装 Redis，离线也能跑；缺点：重启后状态丢失，多实例不共享。
 */
@Service
@Profile("!redis")
public class MemoryShopStatusServiceImpl implements ShopStatusService {

    private final AtomicInteger status = new AtomicInteger(0);

    @Override
    public Integer getStatus() {
        return status.get();
    }

    @Override
    public void setStatus(Integer status) {
        this.status.set(status);
    }
}

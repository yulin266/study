package com.sky.task;

import com.sky.entity.Orders;
import com.sky.mapper.OrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单定时任务：每分钟检查一次，超过 15 分钟未支付的订单自动取消
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class OrderTask {

    private final OrderMapper orderMapper;

    @Scheduled(cron = "0 * * * * ?")
    public void processTimeoutOrder() {
        log.info("定时处理超时订单：{}", LocalDateTime.now());
        LocalDateTime time = LocalDateTime.now().minusMinutes(15);
        List<Orders> ordersList = orderMapper.getByStatusAndOrderTimeLT(1, time);
        if (ordersList != null) {
            for (Orders orders : ordersList) {
                Orders update = new Orders();
                update.setId(orders.getId());
                update.setStatus(6);
                update.setCancelReason("订单超时，自动取消");
                update.setCancelTime(LocalDateTime.now());
                orderMapper.update(update);
                log.info("已取消超时订单：{}", orders.getNumber());
            }
        }
    }

    /**
     * 每天凌晨 1 点把派送中的订单置为已完成（真实项目要按送达时间判断）
     */
    @Scheduled(cron = "0 0 1 * * ?")
    public void processDeliveryOrder() {
        log.info("定时处理派送中订单：{}", LocalDateTime.now());
        List<Orders> ordersList = orderMapper.getByStatusAndOrderTimeLT(4, LocalDateTime.now().minusHours(1));
        if (ordersList != null) {
            for (Orders orders : ordersList) {
                Orders update = new Orders();
                update.setId(orders.getId());
                update.setStatus(5);
                update.setDeliveryTime(LocalDateTime.now());
                orderMapper.update(update);
            }
        }
    }
}

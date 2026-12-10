package com.sky.service.impl;

import com.sky.mapper.DishMapper;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.mapper.UserMapper;
import com.sky.service.WorkspaceService;
import com.sky.vo.BusinessDataVO;
import com.sky.vo.DishOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.SetmealOverViewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class WorkspaceServiceImpl implements WorkspaceService {

    private final OrderMapper orderMapper;
    private final UserMapper userMapper;
    private final DishMapper dishMapper;
    private final SetmealMapper setmealMapper;

    @Override
    public BusinessDataVO getBusinessData(LocalDateTime begin, LocalDateTime end) {
        Map<String, Object> map = new HashMap<>();
        map.put("begin", begin);
        map.put("end", end);
        map.put("status", 5);

        Integer validOrderCount = orderMapper.countByMap(map);
        Double turnover = orderMapper.sumByMap(map);
        turnover = turnover == null ? 0.0 : turnover;

        // 订单完成率 = 有效订单 / 总订单
        Map<String, Object> totalMap = new HashMap<>();
        totalMap.put("begin", begin);
        totalMap.put("end", end);
        Integer totalOrderCount = orderMapper.countByMap(totalMap);
        double orderCompletionRate = totalOrderCount == 0 ? 0.0
                : validOrderCount * 1.0 / totalOrderCount;

        // 平均客单价 = 营业额 / 有效订单数
        double unitPrice = validOrderCount == 0 ? 0.0 : turnover / validOrderCount;

        Integer newUsers = userMapper.countByDateRange(begin, end);

        return BusinessDataVO.builder()
                .turnover(turnover)
                .validOrderCount(validOrderCount)
                .orderCompletionRate(orderCompletionRate)
                .unitPrice(unitPrice)
                .newUsers(newUsers)
                .build();
    }

    @Override
    public OrderOverViewVO getOrderOverView() {
        return OrderOverViewVO.builder()
                .waitingOrders(orderMapper.countByStatus(1) + orderMapper.countByStatus(2))
                .deliveredOrders(orderMapper.countByStatus(4))
                .completedOrders(orderMapper.countByStatus(5))
                .cancelledOrders(orderMapper.countByStatus(6))
                .allOrders(orderMapper.countByStatus(1) + orderMapper.countByStatus(2)
                        + orderMapper.countByStatus(3) + orderMapper.countByStatus(4)
                        + orderMapper.countByStatus(5) + orderMapper.countByStatus(6))
                .build();
    }

    @Override
    public DishOverViewVO getDishOverView() {
        return DishOverViewVO.builder()
                .sold(dishMapper.countByStatus(1))
                .discontinued(dishMapper.countByStatus(0))
                .build();
    }

    @Override
    public SetmealOverViewVO getSetmealOverView() {
        return SetmealOverViewVO.builder()
                .sold(setmealMapper.countByStatus(1))
                .discontinued(setmealMapper.countByStatus(0))
                .build();
    }
}

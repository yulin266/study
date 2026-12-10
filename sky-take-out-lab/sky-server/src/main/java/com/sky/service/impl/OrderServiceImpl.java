package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.context.BaseContext;
import com.sky.dto.*;
import com.sky.entity.AddressBook;
import com.sky.entity.OrderDetail;
import com.sky.entity.Orders;
import com.sky.entity.ShoppingCart;
import com.sky.entity.User;
import com.sky.exception.AddressBookBusinessException;
import com.sky.exception.OrderBusinessException;
import com.sky.exception.ShoppingCartBusinessException;
import com.sky.mapper.*;
import com.sky.result.PageResult;
import com.sky.service.OrderService;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderStatisticsVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;
import com.sky.websocket.WebSocketServer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private static final Integer PENDING_PAYMENT = 1;      // 待付款
    private static final Integer TO_BE_CONFIRMED = 2;      // 待接单
    private static final Integer CONFIRMED = 3;            // 已接单
    private static final Integer DELIVERY_IN_PROGRESS = 4; // 派送中
    private static final Integer COMPLETED = 5;            // 已完成
    private static final Integer CANCELLED = 6;            // 已取消
    private static final Integer UN_PAID = 0;
    private static final Integer PAID = 1;
    private static final Integer REFUND = 2;

    private final OrderMapper orderMapper;
    private final OrderDetailMapper orderDetailMapper;
    private final AddressBookMapper addressBookMapper;
    private final ShoppingCartMapper shoppingCartMapper;
    private final UserMapper userMapper;
    private final WebSocketServer webSocketServer;

    @Override
    @Transactional
    public OrderSubmitVO submit(OrdersSubmitDTO ordersSubmitDTO) {
        Long userId = BaseContext.getCurrentId();
        // 1. 校验地址
        AddressBook addressBook = addressBookMapper.getById(ordersSubmitDTO.getAddressBookId());
        if (addressBook == null) {
            throw new AddressBookBusinessException(MessageConstant.ADDRESS_BOOK_IS_NULL);
        }
        // 2. 校验购物车
        ShoppingCart query = ShoppingCart.builder().userId(userId).build();
        List<ShoppingCart> cartList = shoppingCartMapper.list(query);
        if (cartList == null || cartList.isEmpty()) {
            throw new ShoppingCartBusinessException(MessageConstant.SHOPPING_CART_IS_NULL);
        }
        // 3. 组装订单
        Orders orders = new Orders();
        BeanUtils.copyProperties(ordersSubmitDTO, orders);
        orders.setNumber(String.valueOf(System.currentTimeMillis()));
        orders.setStatus(PENDING_PAYMENT);
        orders.setUserId(userId);
        orders.setOrderTime(LocalDateTime.now());
        orders.setPayStatus(UN_PAID);
        orders.setPhone(addressBook.getPhone());
        orders.setConsignee(addressBook.getConsignee());
        orders.setAddress(buildAddress(addressBook));
        User user = userMapper.getById(userId);
        orders.setUserName(user == null ? "微信用户" : user.getName());
        orderMapper.insert(orders);

        // 4. 订单明细
        List<OrderDetail> details = new ArrayList<>();
        for (ShoppingCart cart : cartList) {
            OrderDetail detail = new OrderDetail();
            BeanUtils.copyProperties(cart, detail);
            detail.setId(null);
            detail.setOrderId(orders.getId());
            details.add(detail);
        }
        orderDetailMapper.insertBatch(details);

        // 5. 清空购物车
        shoppingCartMapper.deleteByUserId(userId);

        return OrderSubmitVO.builder()
                .id(orders.getId())
                .orderNumber(orders.getNumber())
                .orderAmount(orders.getAmount())
                .orderTime(orders.getOrderTime())
                .build();
    }

    private String buildAddress(AddressBook addressBook) {
        StringBuilder sb = new StringBuilder();
        if (addressBook.getProvinceName() != null) sb.append(addressBook.getProvinceName());
        if (addressBook.getCityName() != null) sb.append(addressBook.getCityName());
        if (addressBook.getDistrictName() != null) sb.append(addressBook.getDistrictName());
        if (addressBook.getDetail() != null) sb.append(addressBook.getDetail());
        return sb.toString();
    }

    /**
     * 模拟微信支付：真实项目需要调用微信支付统一下单接口，离线环境直接标记支付成功
     */
    @Override
    public OrderPaymentVO payment(OrdersPaymentDTO ordersPaymentDTO) {
        Long userId = BaseContext.getCurrentId();
        Orders ordersDB = orderMapper.getByNumber(ordersPaymentDTO.getOrderNumber());
        if (ordersDB == null || !ordersDB.getUserId().equals(userId)) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!PENDING_PAYMENT.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders orders = new Orders();
        orders.setId(ordersDB.getId());
        orders.setStatus(TO_BE_CONFIRMED);
        orders.setPayStatus(PAID);
        orders.setCheckoutTime(LocalDateTime.now());
        orderMapper.update(orders);

        // 通知管理端有新订单
        webSocketServer.sendToAllClient("{\"type\":1,\"orderId\":" + ordersDB.getId() + ",\"content\":\"来新订单了\"}");

        OrderPaymentVO vo = new OrderPaymentVO();
        vo.setNonceStr(UUID.randomUUID().toString().replace("-", ""));
        vo.setPaySign("MOCK_PAY_SUCCESS");
        vo.setTimeStamp(String.valueOf(System.currentTimeMillis() / 1000));
        vo.setSignType("RSA");
        vo.setPackageStr("prepay_id=mock-" + ordersDB.getNumber());
        return vo;
    }

    @Override
    public PageResult pageQueryUser(int page, int pageSize, Integer status) {
        PageHelper.startPage(page, pageSize);
        OrdersPageQueryDTO dto = new OrdersPageQueryDTO();
        dto.setUserId(BaseContext.getCurrentId());
        dto.setStatus(status);
        List<Orders> ordersList = orderMapper.pageQuery(dto);
        Page<Orders> p = (Page<Orders>) ordersList;
        List<OrderVO> voList = ordersList.stream().map(this::toOrderVO).collect(Collectors.toList());
        return new PageResult(p.getTotal(), voList);
    }

    private OrderVO toOrderVO(Orders orders) {
        OrderVO orderVO = new OrderVO();
        BeanUtils.copyProperties(orders, orderVO);
        List<OrderDetail> details = orderDetailMapper.getByOrderId(orders.getId());
        orderVO.setOrderDetailList(details);
        orderVO.setOrderDishes(buildOrderDishes(details));
        return orderVO;
    }

    private String buildOrderDishes(List<OrderDetail> details) {
        if (details == null) {
            return "";
        }
        return details.stream()
                .map(d -> d.getName() + "*" + d.getNumber())
                .collect(Collectors.joining(";"));
    }

    @Override
    public OrderVO detail(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        return toOrderVO(orders);
    }

    @Override
    public void cancel(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        // 已接单之后不能再取消（已完成也不行）
        if (orders.getStatus() > TO_BE_CONFIRMED) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(id);
        update.setStatus(CANCELLED);
        update.setCancelReason("用户取消");
        update.setCancelTime(LocalDateTime.now());
        orderMapper.update(update);
    }

    @Override
    @Transactional
    public void repetition(Long id) {
        Long userId = BaseContext.getCurrentId();
        List<OrderDetail> details = orderDetailMapper.getByOrderId(id);
        shoppingCartMapper.deleteByUserId(userId);
        for (OrderDetail detail : details) {
            ShoppingCart cart = new ShoppingCart();
            BeanUtils.copyProperties(detail, cart);
            cart.setId(null);
            cart.setUserId(userId);
            cart.setCreateTime(LocalDateTime.now());
            shoppingCartMapper.insert(cart);
        }
    }

    @Override
    public PageResult conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO) {
        PageHelper.startPage(ordersPageQueryDTO.getPage(), ordersPageQueryDTO.getPageSize());
        List<Orders> ordersList = orderMapper.pageQuery(ordersPageQueryDTO);
        Page<Orders> p = (Page<Orders>) ordersList;
        List<OrderVO> voList = ordersList.stream().map(this::toOrderVO).collect(Collectors.toList());
        return new PageResult(p.getTotal(), voList);
    }

    @Override
    public OrderStatisticsVO statistics() {
        OrderStatisticsVO vo = new OrderStatisticsVO();
        vo.setToBeConfirmed(orderMapper.countByStatus(TO_BE_CONFIRMED));
        vo.setConfirmed(orderMapper.countByStatus(CONFIRMED));
        vo.setDeliveryInProgress(orderMapper.countByStatus(DELIVERY_IN_PROGRESS));
        return vo;
    }

    @Override
    public void confirm(OrdersConfirmDTO ordersConfirmDTO) {
        Orders orders = orderMapper.getById(ordersConfirmDTO.getId());
        if (orders == null || !TO_BE_CONFIRMED.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(ordersConfirmDTO.getId());
        update.setStatus(CONFIRMED);
        orderMapper.update(update);
    }

    @Override
    public void rejection(OrdersRejectionDTO ordersRejectionDTO) {
        Orders orders = orderMapper.getById(ordersRejectionDTO.getId());
        if (orders == null || !TO_BE_CONFIRMED.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(ordersRejectionDTO.getId());
        update.setStatus(CANCELLED);
        update.setRejectionReason(ordersRejectionDTO.getRejectionReason());
        update.setCancelTime(LocalDateTime.now());
        // 已支付的要退款
        if (PAID.equals(orders.getPayStatus())) {
            update.setPayStatus(REFUND);
        }
        orderMapper.update(update);
    }

    @Override
    public void adminCancel(OrdersCancelDTO ordersCancelDTO) {
        Orders orders = orderMapper.getById(ordersCancelDTO.getId());
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        Orders update = new Orders();
        update.setId(ordersCancelDTO.getId());
        update.setStatus(CANCELLED);
        update.setCancelReason(ordersCancelDTO.getCancelReason());
        update.setCancelTime(LocalDateTime.now());
        if (PAID.equals(orders.getPayStatus())) {
            update.setPayStatus(REFUND);
        }
        orderMapper.update(update);
    }

    @Override
    public void delivery(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null || !CONFIRMED.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(id);
        update.setStatus(DELIVERY_IN_PROGRESS);
        orderMapper.update(update);
    }

    @Override
    public void complete(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null || !DELIVERY_IN_PROGRESS.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(id);
        update.setStatus(COMPLETED);
        update.setDeliveryTime(LocalDateTime.now());
        orderMapper.update(update);
    }
}

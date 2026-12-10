package com.sky.mapper;

import com.sky.dto.GoodsSalesDTO;
import com.sky.dto.OrdersPageQueryDTO;
import com.sky.entity.Orders;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface OrderMapper {

    @Insert("insert into orders (number, status, user_id, address_book_id, order_time, checkout_time, pay_method, pay_status, " +
            "amount, remark, phone, address, user_name, consignee, cancel_reason, rejection_reason, cancel_time, " +
            "estimated_delivery_time, delivery_status, delivery_time, pack_amount, tableware_number, tableware_status) " +
            "values (#{number}, #{status}, #{userId}, #{addressBookId}, #{orderTime}, #{checkoutTime}, #{payMethod}, #{payStatus}, " +
            "#{amount}, #{remark}, #{phone}, #{address}, #{userName}, #{consignee}, #{cancelReason}, #{rejectionReason}, #{cancelTime}, " +
            "#{estimatedDeliveryTime}, #{deliveryStatus}, #{deliveryTime}, #{packAmount}, #{tablewareNumber}, #{tablewareStatus})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Orders orders);

    @Update("<script>update orders <set>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "<if test=\"payStatus != null\">pay_status = #{payStatus},</if>" +
            "<if test=\"checkoutTime != null\">checkout_time = #{checkoutTime},</if>" +
            "<if test=\"cancelReason != null\">cancel_reason = #{cancelReason},</if>" +
            "<if test=\"rejectionReason != null\">rejection_reason = #{rejectionReason},</if>" +
            "<if test=\"cancelTime != null\">cancel_time = #{cancelTime},</if>" +
            "<if test=\"estimatedDeliveryTime != null\">estimated_delivery_time = #{estimatedDeliveryTime},</if>" +
            "<if test=\"deliveryTime != null\">delivery_time = #{deliveryTime},</if>" +
            "id = #{id}" +
            "</set> where id = #{id}</script>")
    void update(Orders orders);

    @Select("select * from orders where number = #{number}")
    Orders getByNumber(String number);

    @Select("select * from orders where id = #{id}")
    Orders getById(Long id);

    @Select("<script>select * from orders " +
            "<where>" +
            "<if test=\"number != null and number != ''\"> and number like concat('%', #{number}, '%')</if>" +
            "<if test=\"phone != null and phone != ''\"> and phone like concat('%', #{phone}, '%')</if>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "<if test=\"userId != null\"> and user_id = #{userId}</if>" +
            "<if test=\"beginTime != null\"> and order_time &gt;= #{beginTime}</if>" +
            "<if test=\"endTime != null\"> and order_time &lt;= #{endTime}</if>" +
            "</where> order by order_time desc</script>")
    List<Orders> pageQuery(OrdersPageQueryDTO ordersPageQueryDTO);

    @Select("select count(*) from orders where status = #{status}")
    Integer countByStatus(Integer status);

    /**
     * 根据条件统计订单数量
     * map 中可放：status / begin / end
     */
    @Select("<script>select count(*) from orders <where>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "<if test=\"begin != null\"> and order_time &gt;= #{begin}</if>" +
            "<if test=\"end != null\"> and order_time &lt;= #{end}</if>" +
            "</where></script>")
    Integer countByMap(Map<String, Object> map);

    /**
     * 根据条件统计营业额
     */
    @Select("<script>select sum(amount) from orders <where>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "<if test=\"begin != null\"> and order_time &gt;= #{begin}</if>" +
            "<if test=\"end != null\"> and order_time &lt;= #{end}</if>" +
            "</where></script>")
    Double sumByMap(Map<String, Object> map);

    /**
     * 销量排名前 10
     */
    @Select("select od.name, sum(od.number) as number from order_detail od, orders o " +
            "where od.order_id = o.id and o.status = 5 and o.order_time between #{begin} and #{end} " +
            "group by od.name order by sum(od.number) desc limit 10")
    List<GoodsSalesDTO> getSalesTop10(@Param("begin") LocalDateTime begin, @Param("end") LocalDateTime end);

    /**
     * 查询超时未支付订单（用于定时任务）
     */
    @Select("select * from orders where status = #{status} and order_time < #{time}")
    List<Orders> getByStatusAndOrderTimeLT(@Param("status") Integer status, @Param("time") LocalDateTime time);

    @Select("select count(*) from orders where status = 5 and order_time between #{begin} and #{end}")
    Integer countValidByRange(@Param("begin") LocalDateTime begin, @Param("end") LocalDateTime end);

    @Select("select count(*) from orders where order_time between #{begin} and #{end}")
    Integer countAllByRange(@Param("begin") LocalDateTime begin, @Param("end") LocalDateTime end);
}

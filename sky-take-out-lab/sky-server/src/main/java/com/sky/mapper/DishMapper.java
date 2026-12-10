package com.sky.mapper;

import com.sky.annotation.AutoFill;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.enumeration.OperationType;
import com.sky.vo.DishVO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface DishMapper {

    @AutoFill(OperationType.INSERT)
    @Insert("insert into dish (name, category_id, price, image, description, status, create_time, update_time, create_user, update_user) " +
            "values (#{name}, #{categoryId}, #{price}, #{image}, #{description}, #{status}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Dish dish);

    @Select("<script>select d.*, c.name as category_name from dish d left join category c on d.category_id = c.id " +
            "<where>" +
            "<if test=\"name != null and name != ''\"> and d.name like concat('%', #{name}, '%')</if>" +
            "<if test=\"categoryId != null\"> and d.category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and d.status = #{status}</if>" +
            "</where> order by d.create_time desc</script>")
    List<DishVO> pageQuery(DishPageQueryDTO dishPageQueryDTO);

    @Select("select * from dish where id = #{id}")
    Dish getById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update dish <set>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"categoryId != null\">category_id = #{categoryId},</if>" +
            "<if test=\"price != null\">price = #{price},</if>" +
            "<if test=\"image != null\">image = #{image},</if>" +
            "<if test=\"description != null\">description = #{description},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Dish dish);

    @Delete("<script>delete from dish where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteByIds(@Param("ids") List<Long> ids);

    /**
     * 用户端：按分类和起售状态查询菜品
     */
    @Select("<script>select * from dish " +
            "<where>" +
            "<if test=\"categoryId != null\"> and category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "</where> order by create_time desc</script>")
    List<Dish> list(Dish dish);

    @Select("select count(*) from dish where category_id = #{categoryId}")
    Integer countByCategoryId(Long categoryId);

    @Select("select count(*) from dish where status = #{status}")
    Integer countByStatus(Integer status);

    @Select("select d.* from dish d left join setmeal_dish sd on d.id = sd.dish_id where sd.setmeal_id = #{setmealId}")
    List<Dish> getBySetmealId(Long setmealId);
}

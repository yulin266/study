package com.sky.mapper;

import com.sky.annotation.AutoFill;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Setmeal;
import com.sky.enumeration.OperationType;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface SetmealMapper {

    @AutoFill(OperationType.INSERT)
    @Insert("insert into setmeal (category_id, name, price, status, description, image, create_time, update_time, create_user, update_user) " +
            "values (#{categoryId}, #{name}, #{price}, #{status}, #{description}, #{image}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Setmeal setmeal);

    @Select("<script>select s.*, c.name as category_name from setmeal s left join category c on s.category_id = c.id " +
            "<where>" +
            "<if test=\"name != null and name != ''\"> and s.name like concat('%', #{name}, '%')</if>" +
            "<if test=\"categoryId != null\"> and s.category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and s.status = #{status}</if>" +
            "</where> order by s.create_time desc</script>")
    List<SetmealVO> pageQuery(SetmealPageQueryDTO setmealPageQueryDTO);

    @Select("select * from setmeal where id = #{id}")
    Setmeal getById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update setmeal <set>" +
            "<if test=\"categoryId != null\">category_id = #{categoryId},</if>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"price != null\">price = #{price},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "<if test=\"description != null\">description = #{description},</if>" +
            "<if test=\"image != null\">image = #{image},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Setmeal setmeal);

    @Delete("<script>delete from setmeal where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteByIds(@Param("ids") List<Long> ids);

    /**
     * 用户端：按分类和起售状态查询套餐
     */
    @Select("<script>select * from setmeal " +
            "<where>" +
            "<if test=\"categoryId != null\"> and category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "</where> order by create_time desc</script>")
    List<Setmeal> list(Setmeal setmeal);

    @Select("select count(*) from setmeal where category_id = #{categoryId}")
    Integer countByCategoryId(Long categoryId);

    @Select("select count(*) from setmeal where status = #{status}")
    Integer countByStatus(Integer status);

    /**
     * 用户端：查询套餐包含的菜品
     */
    @Select("select d.name, d.image, d.description, sd.copies from setmeal_dish sd left join dish d on sd.dish_id = d.id where sd.setmeal_id = #{setmealId}")
    List<DishItemVO> getDishItemBySetmealId(Long setmealId);
}

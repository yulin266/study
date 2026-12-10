package com.sky.mapper;

import com.sky.entity.SetmealDish;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SetmealDishMapper {

    @Insert("<script>insert into setmeal_dish (setmeal_id, dish_id, name, price, copies) values " +
            "<foreach collection='setmealDishes' item='sd' separator=','>(#{sd.setmealId}, #{sd.dishId}, #{sd.name}, #{sd.price}, #{sd.copies})</foreach></script>")
    void insertBatch(@Param("setmealDishes") List<SetmealDish> setmealDishes);

    @Select("select * from setmeal_dish where setmeal_id = #{setmealId}")
    List<SetmealDish> getBySetmealId(Long setmealId);

    @Delete("<script>delete from setmeal_dish where setmeal_id in " +
            "<foreach collection='setmealIds' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteBySetmealIds(@Param("setmealIds") List<Long> setmealIds);

    /**
     * 查询这些菜品被多少个套餐关联
     */
    @Select("<script>select count(*) from setmeal_dish where dish_id in " +
            "<foreach collection='dishIds' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    Integer countByDishIds(@Param("dishIds") List<Long> dishIds);
}

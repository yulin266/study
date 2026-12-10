package com.sky.service;

import com.sky.dto.DishDTO;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.result.PageResult;
import com.sky.vo.DishVO;

import java.util.List;

public interface DishService {

    void saveWithFlavor(DishDTO dishDTO);

    PageResult pageQuery(DishPageQueryDTO dishPageQueryDTO);

    DishVO getByIdWithFlavor(Long id);

    void updateWithFlavor(DishDTO dishDTO);

    void deleteBatch(List<Long> ids);

    List<Dish> list(Long categoryId);

    /**
     * 用户端：按分类查询起售中的菜品，并带上口味
     */
    List<DishVO> listWithFlavor(Long categoryId);

    void startOrStop(Integer status, Long id);
}

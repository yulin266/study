package com.sky.service;

import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Setmeal;
import com.sky.result.PageResult;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;

import java.util.List;

public interface SetmealService {

    void saveWithDish(SetmealDTO setmealDTO);

    PageResult pageQuery(SetmealPageQueryDTO setmealPageQueryDTO);

    SetmealVO getByIdWithDish(Long id);

    void update(SetmealDTO setmealDTO);

    void deleteBatch(List<Long> ids);

    List<Setmeal> list(Long categoryId);

    /**
     * 用户端：按分类查询起售中的套餐（带 VO 扩展字段）
     */
    List<SetmealVO> listWithCategory(Long categoryId);

    void startOrStop(Integer status, Long id);

    List<DishItemVO> getDishItemById(Long id);
}

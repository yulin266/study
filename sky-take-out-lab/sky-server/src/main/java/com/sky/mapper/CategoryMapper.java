package com.sky.mapper;

import com.sky.annotation.AutoFill;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.enumeration.OperationType;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface CategoryMapper {

    @AutoFill(OperationType.INSERT)
    @Insert("insert into category (type, name, sort, status, create_time, update_time, create_user, update_user) " +
            "values (#{type}, #{name}, #{sort}, #{status}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Category category);

    @Select("<script>select * from category " +
            "<where>" +
            "<if test=\"name != null and name != ''\"> and name like concat('%', #{name}, '%')</if>" +
            "<if test=\"type != null\"> and type = #{type}</if>" +
            "</where> order by sort asc, create_time desc</script>")
    List<Category> pageQuery(CategoryPageQueryDTO categoryPageQueryDTO);

    @Delete("delete from category where id = #{id}")
    void deleteById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update category <set>" +
            "<if test=\"type != null\">type = #{type},</if>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"sort != null\">sort = #{sort},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Category category);

    /**
     * 条件查询分类：type 为空查全部（管理端），type 有值只查该类型（用户端）
     */
    @Select("<script>select * from category " +
            "<where><if test=\"type != null\"> and type = #{type}</if></where>" +
            " order by sort asc, create_time desc</script>")
    List<Category> list(Integer type);
}

package com.sky.mapper;

import com.sky.annotation.AutoFill;
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.entity.Employee;
import com.sky.enumeration.OperationType;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface EmployeeMapper {

    @Select("select * from employee where username = #{username}")
    Employee getByUsername(String username);

    @Insert("insert into employee (name, username, password, phone, sex, id_number, status, create_time, update_time, create_user, update_user) " +
            "values (#{name}, #{username}, #{password}, #{phone}, #{sex}, #{idNumber}, #{status}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    @AutoFill(OperationType.INSERT)
    void insert(Employee employee);

    @Select("<script>select * from employee " +
            "<where><if test=\"name != null and name != ''\"> and name like concat('%', #{name}, '%')</if></where>" +
            " order by create_time desc</script>")
    List<Employee> pageQuery(EmployeePageQueryDTO employeePageQueryDTO);

    @Select("select * from employee where id = #{id}")
    Employee getById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update employee <set>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"username != null\">username = #{username},</if>" +
            "<if test=\"password != null\">password = #{password},</if>" +
            "<if test=\"phone != null\">phone = #{phone},</if>" +
            "<if test=\"sex != null\">sex = #{sex},</if>" +
            "<if test=\"idNumber != null\">id_number = #{idNumber},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Employee employee);
}

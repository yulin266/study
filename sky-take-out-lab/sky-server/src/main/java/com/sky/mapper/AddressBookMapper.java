package com.sky.mapper;

import com.sky.entity.AddressBook;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface AddressBookMapper {

    @Select("select * from address_book where user_id = #{userId} order by is_default desc, id desc")
    List<AddressBook> listByUserId(Long userId);

    @Insert("insert into address_book (user_id, consignee, phone, sex, province_code, province_name, city_code, city_name, " +
            "district_code, district_name, detail, label, is_default) " +
            "values (#{userId}, #{consignee}, #{phone}, #{sex}, #{provinceCode}, #{provinceName}, #{cityCode}, #{cityName}, " +
            "#{districtCode}, #{districtName}, #{detail}, #{label}, #{isDefault})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(AddressBook addressBook);

    @Select("select * from address_book where id = #{id}")
    AddressBook getById(Long id);

    @Update("<script>update address_book <set>" +
            "<if test=\"consignee != null\">consignee = #{consignee},</if>" +
            "<if test=\"phone != null\">phone = #{phone},</if>" +
            "<if test=\"sex != null\">sex = #{sex},</if>" +
            "<if test=\"provinceCode != null\">province_code = #{provinceCode},</if>" +
            "<if test=\"provinceName != null\">province_name = #{provinceName},</if>" +
            "<if test=\"cityCode != null\">city_code = #{cityCode},</if>" +
            "<if test=\"cityName != null\">city_name = #{cityName},</if>" +
            "<if test=\"districtCode != null\">district_code = #{districtCode},</if>" +
            "<if test=\"districtName != null\">district_name = #{districtName},</if>" +
            "<if test=\"detail != null\">detail = #{detail},</if>" +
            "<if test=\"label != null\">label = #{label},</if>" +
            "<if test=\"isDefault != null\">is_default = #{isDefault},</if>" +
            "id = #{id}" +
            "</set> where id = #{id}</script>")
    void update(AddressBook addressBook);

    @Delete("delete from address_book where id = #{id}")
    void deleteById(Long id);

    @Select("select * from address_book where user_id = #{userId} and is_default = 1 limit 1")
    AddressBook getDefaultByUserId(Long userId);

    @Update("update address_book set is_default = 0 where user_id = #{userId}")
    void updateIsDefaultToZeroByUserId(Long userId);
}

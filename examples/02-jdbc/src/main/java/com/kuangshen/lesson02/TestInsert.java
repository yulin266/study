package com.kuangshen.lesson02;

import com.kuangshen.lesson02.utils.JdbcUtils;

public class TestInsert {
    public static void main(String[] args) throws Exception {
        String sql = "INSERT INTO users (name, password, email, birthday) VALUES (?, ?, ?, ?)";
        try (var connection = JdbcUtils.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, "demo-user");
            statement.setString(2, "learning-only");
            statement.setString(3, "demo@example.com");
            statement.setDate(4, java.sql.Date.valueOf("2000-01-01"));
            System.out.println("插入行数：" + statement.executeUpdate());
        }
    }
}

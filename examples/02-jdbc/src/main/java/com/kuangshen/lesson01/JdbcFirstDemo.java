package com.kuangshen.lesson01;

import com.kuangshen.lesson02.utils.JdbcUtils;

public class JdbcFirstDemo {
    public static void main(String[] args) throws Exception {
        try (var connection = JdbcUtils.getConnection();
             var statement = connection.prepareStatement("SELECT id, name, email, birthday FROM users");
             var rows = statement.executeQuery()) {
            while (rows.next()) {
                System.out.printf("id=%s, name=%s, email=%s, birthday=%s%n",
                        rows.getObject("id"), rows.getString("name"),
                        rows.getString("email"), rows.getObject("birthday"));
            }
        }
    }
}

package com.kuangshen.lesson01;

import javax.xml.transform.Result;
import java.sql.*;

public class JdbcFirstDemo {
    public static void main(String[] args) throws Exception, SQLException {
    //1.加载驱动
    Class.forName("com.mysql.jdbc.Driver");
    //2.用户信息
    String url = "jdbc:mysql://localhost:3306/jdbcstudy?useUnicode=true&characterEncoding=utf8&useSSL=true" ;
        String user = "root";
        String password = "123456";
    //3.连接成功，数据库对象
        Connection connection = DriverManager.getConnection(url, user, password);
    //4.执行sql对象
        Statement statement = connection.createStatement();

    //5.执行sql对象去执行sql，可能存在的结果，查看返回结果
        String sql = "select * from users";
        ResultSet resultSet = statement.executeQuery(sql);
        while (resultSet.next()) {
            System.out.println("id="+resultSet.getObject("id"));
            System.out.println("name="+resultSet.getObject("NAME"));
            System.out.println("pwd="+resultSet.getObject("PASSWORD"));
            System.out.println("email="+resultSet.getObject("EMAIL"));
            System.out.println("birth="+resultSet.getObject("birthday"));
        }
    //6.释放链接
        resultSet.close();
        statement.close();
        connection.close();
}
}

package com.kuangshen.lesson02;

import com.kuangshen.lesson02.utils.JdbcUtils;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

public class TestInsert {
    public static void main(String[] args) {
        Connection conn = null;
        Statement stmt = null;
        ResultSet rs = null;
        try{
            conn  =  JdbcUtils.getConnection();
            conn.createStatement() ;
            String sql = "insert into users (id, name, age) values (1, 'kuangshen', 18)";
            int i = stmt.executeUpdate(sql);
            if(i > 0){
                System.out.println("插入成功");
            }
        }
        catch(Exception e){
            e.printStackTrace();
        }
        finally{
            JdbcUtils.release(conn, stmt, rs);
        }
    }

}

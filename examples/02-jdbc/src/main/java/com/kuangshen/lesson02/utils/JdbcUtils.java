package com.kuangshen.lesson02.utils;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Properties;

public final class JdbcUtils {
    private static final Properties CONFIG = new Properties();
    static {
        try (InputStream input = JdbcUtils.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (input == null) throw new IllegalStateException("缺少 db.properties");
            CONFIG.load(input);
            Class.forName(CONFIG.getProperty("driver"));
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }
    private JdbcUtils() { }
    private static String setting(String env, String key) {
        String value = System.getenv(env);
        return value != null ? value : CONFIG.getProperty(key);
    }
    public static Connection getConnection() throws java.sql.SQLException {
        return DriverManager.getConnection(setting("JDBC_URL", "url"),
                setting("JDBC_USERNAME", "username"), setting("JDBC_PASSWORD", "password"));
    }
    public static void release(Connection conn, Statement stmt, ResultSet rs) {
        close(rs);
        close(stmt);
        close(conn);
    }
    private static void close(AutoCloseable resource) {
        if (resource != null) {
            try { resource.close(); } catch (Exception e) { e.printStackTrace(); }
        }
    }
}

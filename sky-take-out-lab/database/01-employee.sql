-- ============================================================
-- 第 2 课：员工表
-- 学习工程使用独立数据库 sky_take_out_lab，不会影响参考工程的 sky_take_out
-- ============================================================

CREATE DATABASE IF NOT EXISTS `sky_take_out_lab`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;

USE `sky_take_out_lab`;

DROP TABLE IF EXISTS `employee`;

CREATE TABLE `employee`
(
    `id`          bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(32) NOT NULL COMMENT '姓名',
    `username`    varchar(32) NOT NULL COMMENT '用户名',
    `password`    varchar(64) NOT NULL COMMENT '密码（MD5 摘要）',
    `phone`       varchar(11) NOT NULL COMMENT '手机号',
    `sex`         varchar(2)  NOT NULL COMMENT '性别 0 女 1 男',
    `id_number`   varchar(18) NOT NULL COMMENT '身份证号',
    `status`      int         NOT NULL DEFAULT '1' COMMENT '状态 0 禁用 1 启用',
    `create_time` datetime DEFAULT NULL COMMENT '创建时间',
    `update_time` datetime DEFAULT NULL COMMENT '更新时间',
    `create_user` bigint   DEFAULT NULL COMMENT '创建人',
    `update_user` bigint   DEFAULT NULL COMMENT '修改人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `idx_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='员工信息';

-- 初始管理员：admin / 123456
-- 密码字段存的是 123456 的 MD5：e10adc3949ba59abbe56e057f20f883e
INSERT INTO `employee` (`name`, `username`, `password`, `phone`, `sex`, `id_number`,
                        `status`, `create_time`, `update_time`, `create_user`, `update_user`)
VALUES ('管理员', 'admin', 'e10adc3949ba59abbe56e057f20f883e', '13800000000', '1',
        '110101199001011234', 1, now(), now(), 1, 1);

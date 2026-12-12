USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `employee`;

CREATE TABLE `employee`
(
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(32) NOT NULL COMMENT '姓名',
    `username`    VARCHAR(32) NOT NULL COMMENT '用户名',
    `password`    VARCHAR(64) NOT NULL COMMENT '密码（MD5 摘要）',
    `phone`       VARCHAR(11) NOT NULL COMMENT '手机号',
    `sex`         VARCHAR(2)  NOT NULL COMMENT '性别 0 女 1 男',
    `id_number`   VARCHAR(18) NOT NULL COMMENT '身份证号',
    `status`      INT         NOT NULL DEFAULT '1' COMMENT '状态 0 禁用 1 启用',
    `create_time` DATETIME DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME DEFAULT NULL COMMENT '更新时间',
    `create_user` BIGINT   DEFAULT NULL COMMENT '创建人',
    `update_user` BIGINT   DEFAULT NULL COMMENT '修改人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `idx_username` (`username`)
) ENGINE = INNODB
  DEFAULT CHARSET = utf8mb4 COMMENT ='员工信息';

-- 初始管理员：admin / 123456
-- 密码字段是 123456 的 MD5：e10adc3949ba59abbe56e057f20f883e
INSERT INTO `employee` (`name`, `username`, `password`, `phone`, `sex`, `id_number`,
                        `status`, `create_time`, `update_time`, `create_user`, `update_user`)
VALUES ('管理员', 'admin', 'e10adc3949ba59abbe56e057f20f883e', '13800000000', '1',
        '110101199001011234', 1, NOW(), NOW(), 1, 1);`employee`
-- 登录日志表
CREATE TABLE IF NOT EXISTS login_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    username VARCHAR(32) COMMENT '用户名',
    login_ip VARCHAR(50) COMMENT '登录IP',
    login_time DATETIME COMMENT '登录时间',
    status INT COMMENT '状态：0失败 1成功',
    fail_reason VARCHAR(100) COMMENT '失败原因'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志表';

-- 添加索引
CREATE INDEX idx_login_log_username ON login_log(username);
CREATE INDEX idx_login_log_login_time ON login_log(login_time);

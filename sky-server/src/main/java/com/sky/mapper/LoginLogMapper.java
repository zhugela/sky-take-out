package com.sky.mapper;

import com.sky.entity.LoginLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

/**
 * 登录日志Mapper
 */
@Mapper
public interface LoginLogMapper {

    /**
     * 插入登录日志
     */
    @Insert("INSERT INTO login_log(username, login_ip, login_time, status, fail_reason) " +
            "VALUES(#{username}, #{loginIp}, #{loginTime}, #{status}, #{failReason})")
    void insert(LoginLog loginLog);

}

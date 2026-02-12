package com.sky.mapper;

import com.sky.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface UserMapper {
    /**
     * 根据openid查询用户
     *
     * @param openid
     * @return
     */
    @Select("select * from user where openid = #{openid}")
    User selectByOpenid(String openid);

    /**
     * 插入用户
     *
     * @param user
     */

    void insert(User user);
    /**
     * 根据用户id查询用户
     *
     * @param userId
     * @return
     */
    @Select("select * from user where id = #{userId}")
    User selectById(Long userId);
    /**
     * 根据动态条件统计用户数量
     * @param map
     * @return
     */
    Integer countByMap(Map<String, Object> map);

    /**
     * 按日期分组统计新增用户数（GROUP BY优化，N次查询→1次）
     * @param map 参数：begin, end
     * @return 每天的日期和新增用户数
     */
    List<Map<String, Object>> countByDateRange(Map<String, Object> map);
}

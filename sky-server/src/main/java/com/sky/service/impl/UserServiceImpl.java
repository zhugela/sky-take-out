package com.sky.service.impl;

import com.alibaba.fastjson.JSONObject;
import com.sky.constant.ErrorCode;
import com.sky.constant.MessageConstant;
import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;
import com.sky.exception.BaseException;
import com.sky.exception.LoginFailedException;
import com.sky.mapper.UserMapper;
import com.sky.properties.WeChatProperties;
import com.sky.service.UserService;
import com.sky.utils.HttpClientUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class UserServiceImpl implements UserService {

    /** 微信登录接口地址 */
    private static final String WX_LOGIN_URL = "https://api.weixin.qq.com/sns/jscode2session";

    @Autowired
    private WeChatProperties weChatProperties;
    @Autowired
    private UserMapper userMapper;

    /**
     * 微信登录
     * 【改进点1】增加code参数校验
     * 【改进点2】移除多余import（@RequestBody、RestTemplate）
     * 【改进点3】常量名从WX_LOGIN改为WX_LOGIN_URL更语义化
     *
     * @param userLoginDTO 登录参数（包含微信授权码）
     * @return 用户实体
     */
    @Override
    public User wxLogin(UserLoginDTO userLoginDTO) {
        // 【改进点1】校验code不为空
        if (userLoginDTO == null || userLoginDTO.getCode() == null || userLoginDTO.getCode().trim().isEmpty()) {
            log.warn("微信登录失败，授权码为空");
            throw new BaseException(ErrorCode.WX_CODE_EMPTY_ERROR, "微信授权码不能为空");
        }

        String openid = getOpenid(userLoginDTO.getCode());

        // 判断openid是否为空（微信接口返回异常）
        if (openid == null || openid.isEmpty()) {
            log.warn("微信登录失败，获取openid为空, code={}", userLoginDTO.getCode());
            throw new LoginFailedException(MessageConstant.LOGIN_FAILED);
        }

        // 判断当前用户是否为新用户，如果是新用户自动完成注册
        User user = userMapper.selectByOpenid(openid);
        if (user == null) {
            user = User.builder()
                    .openid(openid)
                    .createTime(LocalDateTime.now())
                    .build();
            userMapper.insert(user);
            log.info("新用户注册成功, userId={}, openid={}", user.getId(), openid);
        } else {
            log.info("用户登录成功, userId={}", user.getId());
        }

        return user;
    }

    /**
     * 调用微信服务接口，获取微信用户的openid
     * 【改进点4】增加微信API错误码校验（errcode != 0 表示失败）
     * 【改进点5】增加异常捕获，防止HTTP请求失败导致系统崩溃
     *
     * @param code 微信授权码
     * @return openid
     */
    private String getOpenid(String code) {
        Map<String, String> map = new HashMap<>();
        map.put("appid", weChatProperties.getAppid());
        map.put("secret", weChatProperties.getSecret());
        map.put("js_code", code);
        map.put("grant_type", "authorization_code");

        String json;
        try {
            json = HttpClientUtil.doGet(WX_LOGIN_URL, map);
        } catch (Exception e) {
            // 【改进点5】捕获HTTP请求异常
            log.error("调用微信接口异常: {}", e.getMessage(), e);
            throw new BaseException(ErrorCode.WX_API_ERROR, "微信接口调用失败: " + e.getMessage());
        }

        // 【改进点4】校验返回结果
        if (json == null || json.isEmpty()) {
            log.error("微信接口返回为空");
            throw new BaseException(ErrorCode.WX_API_ERROR, "微信接口返回为空");
        }

        JSONObject jsonObject = JSONObject.parseObject(json);

        // 校验微信接口错误码（errcode非0表示调用失败）
        Integer errcode = jsonObject.getInteger("errcode");
        if (errcode != null && errcode != 0) {
            String errmsg = jsonObject.getString("errmsg");
            log.error("微信接口返回错误, errcode={}, errmsg={}", errcode, errmsg);
            throw new BaseException(ErrorCode.WX_LOGIN_FAILED_ERROR,
                    "微信登录失败: " + errmsg);
        }

        return jsonObject.getString("openid");
    }
}

package com.sky.controller.user;

import com.sky.constant.JwtClaimsConstant;
import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;
import com.sky.properties.JwtProperties;
import com.sky.result.Result;
import com.sky.service.UserService;
import com.sky.utils.JwtUtil;
import com.sky.vo.UserLoginVO;
import io.jsonwebtoken.Claims;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 用户端 - 用户接口（登录/退出）
 *
 * <p>提供微信小程序登录和退出功能。
 * 登录流程：前端获取微信授权码code → 后端调微信API换openid → 自动注册/登录 → 返回JWT
 * 退出流程：将当前JWT令牌加入Redis黑名单，使其立即失效
 */
@Slf4j
@RestController
@RequestMapping("/user/user")
@Api(tags = "C端-用户接口")
public class UserController {

    /** Redis Key前缀：Token黑名单（与管理端共用前缀，统一管理） */
    private static final String TOKEN_BLACKLIST_PREFIX = "token:blacklist:";

    @Autowired
    private UserService userService;
    @Autowired
    private JwtProperties jwtProperties;
    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 微信登录
     * 流程：前端获取微信授权码code → 后端调微信API换openid → 自动注册/登录 → 返回JWT
     *
     * @param userLoginDTO 包含微信授权码code
     * @return 登录结果（用户ID、openid、JWT令牌）
     */
    @PostMapping("/login")
    @ApiOperation("微信登录")
    public Result<UserLoginVO> login(@RequestBody UserLoginDTO userLoginDTO) {
        log.info("微信用户登录, code={}", userLoginDTO.getCode());

        // 1. 调用Service执行微信登录（内含code校验、微信API调用、自动注册）
        User user = userService.wxLogin(userLoginDTO);

        // 2. 为微信用户生成JWT令牌
        Map<String, Object> claims = new HashMap<>();
        claims.put(JwtClaimsConstant.USER_ID, user.getId());
        String token = JwtUtil.createJWT(
                jwtProperties.getUserSecretKey(),
                jwtProperties.getUserTtl(),
                claims);

        // 3. 构建并返回登录结果VO
        UserLoginVO userLoginVO = UserLoginVO.builder()
                .id(user.getId())
                .openid(user.getOpenid())
                .token(token)
                .build();

        log.info("微信用户登录成功, userId={}", user.getId());
        return Result.success(userLoginVO);
    }

    /**
     * 用户退出
     * 将当前JWT令牌加入Redis黑名单，使其在剩余有效期内无法再被使用。
     * 前端同时需要清除本地存储的token。
     *
     * @param request HTTP请求（用于获取请求头中的token）
     * @return 操作结果
     */
    @PostMapping("/logout")
    @ApiOperation("用户退出")
    public Result<String> logout(HttpServletRequest request) {
        String token = request.getHeader(jwtProperties.getUserTokenName());
        if (token != null && !token.isEmpty()) {
            try {
                // 解析Token获取过期时间
                Claims claims = JwtUtil.parseJWT(jwtProperties.getUserSecretKey(), token);
                long expireTime = claims.getExpiration().getTime() - System.currentTimeMillis();
                if (expireTime > 0) {
                    // 将Token加入黑名单，过期时间与Token剩余有效期一致
                    redisTemplate.opsForValue().set(
                            TOKEN_BLACKLIST_PREFIX + token, "1",
                            expireTime, TimeUnit.MILLISECONDS);
                    log.info("用户端Token已加入黑名单，剩余有效期：{}ms", expireTime);
                }
            } catch (Exception e) {
                // Token已过期或无效，无需加入黑名单
                log.info("用户端Token已过期或无效，无需加入黑名单");
            }
        }
        return Result.success();
    }
}

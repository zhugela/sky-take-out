package com.sky.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.constant.ErrorCode;
import com.sky.constant.JwtClaimsConstant;
import com.sky.context.BaseContext;
import com.sky.properties.JwtProperties;
import com.sky.result.Result;
import com.sky.utils.JwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.SignatureException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * JWT令牌校验拦截器（管理端）
 * 
 * 校验失败时返回规范的JSON响应，而非空401
 */
@Component
@Slf4j
public class JwtTokenAdminInterceptor implements HandlerInterceptor {

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    /** Redis Key前缀：Token黑名单 */
    private static final String TOKEN_BLACKLIST_PREFIX = "token:blacklist:";

    /**
     * 校验jwt
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 判断当前拦截到的是Controller的方法还是其他资源
        if (!(handler instanceof HandlerMethod)) {
            // 当前拦截到的不是动态方法，直接放行
            return true;
        }

        // 1、从请求头中获取令牌
        String token = request.getHeader(jwtProperties.getAdminTokenName());

        // 2、令牌为空
        if (token == null || token.isEmpty()) {
            log.warn("请求未携带Token，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
            return false;
        }

        // 3、检查Token是否在黑名单中（已注销的Token）
        Boolean isBlacklisted = redisTemplate.hasKey(TOKEN_BLACKLIST_PREFIX + token);
        if (Boolean.TRUE.equals(isBlacklisted)) {
            log.warn("Token已被注销（在黑名单中），URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.TOKEN_INVALID_ERROR, "令牌已失效，请重新登录");
            return false;
        }

        // 4、校验令牌
        try {
            log.info("jwt校验: {}", token);
            Claims claims = JwtUtil.parseJWT(jwtProperties.getAdminSecretKey(), token);
            Long empId = Long.valueOf(claims.get(JwtClaimsConstant.EMP_ID).toString());
            log.info("当前员工id: {}", empId);
            
            // 将员工ID存入ThreadLocal，供后续使用
            BaseContext.setCurrentId(empId);
            
            // 5、校验通过，放行
            return true;
            
        } catch (ExpiredJwtException ex) {
            // Token已过期
            log.warn("Token已过期，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.TOKEN_EXPIRED_ERROR, "登录已过期，请重新登录");
            return false;
            
        } catch (MalformedJwtException ex) {
            // Token格式错误
            log.warn("Token格式错误，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.TOKEN_INVALID_ERROR, "无效的登录凭证");
            return false;
            
        } catch (SignatureException ex) {
            // Token签名错误
            log.warn("Token签名验证失败，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.TOKEN_INVALID_ERROR, "登录凭证被篡改");
            return false;
            
        } catch (Exception ex) {
            // 其他异常
            log.error("Token校验异常，URI: {}", request.getRequestURI(), ex);
            writeErrorResponse(response, ErrorCode.NOT_LOGIN_ERROR, "登录状态异常，请重新登录");
            return false;
        }
    }

    /**
     * 请求完成后清理ThreadLocal
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        BaseContext.removeCurrentId();
    }

    /**
     * 写入错误响应
     */
    private void writeErrorResponse(HttpServletResponse response, ErrorCode errorCode, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        
        Result<Void> result = Result.error(errorCode, message);
        response.getWriter().write(objectMapper.writeValueAsString(result));
    }
}

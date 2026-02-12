/**
 * ============================================================
 * 文件: JwtTokenAdminInterceptor.java
 * 模块: JWT令牌校验拦截器（管理端）
 * 路径: sky-server/src/main/java/com/sky/interceptor/
 * ============================================================
 * 
 * 【职责】
 * 1. 拦截需要登录的请求
 * 2. 校验JWT令牌有效性
 * 3. 将用户ID存入ThreadLocal
 * 4. 请求完成后清理ThreadLocal
 * 
 * 【执行时机】
 * 请求 → DispatcherServlet → 拦截器preHandle → Controller → 拦截器afterCompletion → 响应
 * 
 * 【配置位置】
 * WebMvcConfiguration.java:
 * registry.addInterceptor(jwtTokenAdminInterceptor)
 *         .addPathPatterns("/admin/**")
 *         .excludePathPatterns("/admin/employee/login");  // 登录接口不拦截
 */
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
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@Component  // 注册为Spring Bean
@Slf4j
public class JwtTokenAdminInterceptor implements HandlerInterceptor {

    @Autowired
    private JwtProperties jwtProperties;  // JWT配置

    @Autowired
    private ObjectMapper objectMapper;    // JSON序列化工具

    /**
     * 请求处理之前执行（Controller方法执行前）
     * 
     * @return true=放行，false=拦截
     */
    @Override
    public boolean preHandle(HttpServletRequest request, 
                            HttpServletResponse response, 
                            Object handler) throws Exception {
        
        // ========== 第1步：判断是否需要拦截 ==========
        // handler 是请求对应的处理器
        // HandlerMethod = Controller的方法
        // 静态资源等非方法请求，直接放行
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        // ========== 第2步：从请求头获取令牌 ==========
        // jwtProperties.getAdminTokenName() = "token"（配置文件）
        String token = request.getHeader(jwtProperties.getAdminTokenName());

        // ========== 第3步：令牌为空检查 ==========
        if (token == null || token.isEmpty()) {
            log.warn("请求未携带Token，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
            return false;  // 拦截请求，不会进入Controller
            // 返回：{"code": 40100, "msg": "请先登录", "data": null}
        }

        // ========== 第4步：解析并校验令牌 ==========
        try {
            log.info("jwt校验: {}", token);
            
            // 解析JWT（如果签名错误或过期会抛异常）
            Claims claims = JwtUtil.parseJWT(jwtProperties.getAdminSecretKey(), token);
            
            // 从令牌中提取员工ID
            Long empId = Long.valueOf(claims.get(JwtClaimsConstant.EMP_ID).toString());
            log.info("当前员工id: {}", empId);
            
            // ========== 第5步：存入ThreadLocal ==========
            // 【重点】为什么用ThreadLocal？
            // 1. 一次请求一个线程，ThreadLocal保证线程隔离
            // 2. 后续Service、Mapper可以随时获取当前用户ID
            // 3. 无需通过参数层层传递
            BaseContext.setCurrentId(empId);
            
            return true;  // 校验通过，放行请求
            
        } catch (ExpiredJwtException ex) {
            // ========== 异常1：Token已过期 ==========
            // JWT的exp字段小于当前时间
            log.warn("Token已过期，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.TOKEN_EXPIRED_ERROR, "登录已过期，请重新登录");
            return false;
            // 返回：{"code": 40101, "msg": "登录已过期，请重新登录", "data": null}
            
        } catch (MalformedJwtException ex) {
            // ========== 异常2：Token格式错误 ==========
            // 比如：token = "abc"（不是合法的JWT格式）
            log.warn("Token格式错误，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.TOKEN_INVALID_ERROR, "无效的登录凭证");
            return false;
            
        } catch (SignatureException ex) {
            // ========== 异常3：Token签名验证失败 ==========
            // 说明token被篡改，或者密钥不对
            log.warn("Token签名验证失败，URI: {}", request.getRequestURI());
            writeErrorResponse(response, ErrorCode.TOKEN_INVALID_ERROR, "登录凭证被篡改");
            return false;
            // 返回：{"code": 40102, "msg": "登录凭证被篡改", "data": null}
            
        } catch (Exception ex) {
            // ========== 异常4：其他未知异常 ==========
            log.error("Token校验异常，URI: {}", request.getRequestURI(), ex);
            writeErrorResponse(response, ErrorCode.NOT_LOGIN_ERROR, "登录状态异常，请重新登录");
            return false;
        }
    }

    /**
     * 请求完成后执行（视图渲染之后）
     * 
     * 【重要】清理ThreadLocal，防止内存泄漏！
     * 
     * 为什么会内存泄漏？
     * 1. Tomcat使用线程池，线程会被复用
     * 2. 如果不清理，下一个请求可能读到上一个用户的ID
     * 3. ThreadLocal的key是弱引用，但value是强引用
     *    如果不remove，value永远不会被GC
     */
    @Override
    public void afterCompletion(HttpServletRequest request, 
                               HttpServletResponse response, 
                               Object handler, 
                               Exception ex) {
        BaseContext.removeCurrentId();  // 必须清理！
    }

    /**
     * 写入JSON错误响应
     * 
     * 思考：为什么不能直接throw异常让GlobalExceptionHandler处理？
     * 答案：拦截器在Controller之前执行，
     *      此时还没进入Spring MVC的异常处理流程
     */
    private void writeErrorResponse(HttpServletResponse response, 
                                   ErrorCode errorCode, 
                                   String message) throws IOException {
        // 设置HTTP状态码 401
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        // 设置响应类型为JSON
        response.setContentType("application/json;charset=UTF-8");
        
        // 构造统一响应格式
        Result<Void> result = Result.error(errorCode, message);
        
        // 写入响应体
        response.getWriter().write(objectMapper.writeValueAsString(result));
    }
}

/**
 * ============================================================
 * 【扩展阅读】ThreadLocal原理
 * ============================================================
 * 
 * 每个Thread对象内部有一个ThreadLocalMap：
 * 
 * Thread {
 *     ThreadLocal.ThreadLocalMap threadLocals;
 * }
 * 
 * ThreadLocalMap结构：
 * key = ThreadLocal对象（弱引用）
 * value = 存储的值（强引用）
 * 
 * set(): 当前线程的map.put(this, value)
 * get(): 当前线程的map.get(this)
 * remove(): 当前线程的map.remove(this)
 * 
 * 内存泄漏场景：
 * 1. 使用完ThreadLocal后不remove
 * 2. ThreadLocal对象被回收（key变null）
 * 3. value还在，但无法访问（内存泄漏）
 * 
 * 解决方案：
 * 1. 使用完后调用remove()
 * 2. 在拦截器afterCompletion中统一清理
 */



/**
 * ============================================================
 * 文件: JwtUtil.java
 * 模块: JWT令牌工具类
 * 路径: sky-common/src/main/java/com/sky/utils/
 * ============================================================
 * 
 * 【JWT结构】
 * JWT由三部分组成，用.分隔：
 * 
 * eyJhbGciOiJIUzI1NiJ9.eyJlbXBJZCI6MX0.xxxxxxxxxxxxxxxx
 * └──────Header──────┘ └────Payload────┘ └───Signature───┘
 * 
 * Header: {"alg": "HS256"}  → Base64编码
 * Payload: {"empId": 1, "exp": 1234567890}  → Base64编码
 * Signature: HMACSHA256(base64(header) + "." + base64(payload), secretKey)
 * 
 * 【依赖】
 * <dependency>
 *     <groupId>io.jsonwebtoken</groupId>
 *     <artifactId>jjwt</artifactId>
 *     <version>0.9.1</version>
 * </dependency>
 */
package com.sky.utils;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

public class JwtUtil {
    
    /**
     * 生成JWT令牌
     * 
     * @param secretKey  签名密钥（必须保密，泄露则令牌可被伪造）
     * @param ttlMillis  过期时间（毫秒），如 7200000 = 2小时
     * @param claims     自定义数据（如用户ID、用户名）
     * @return           生成的JWT字符串
     * 
     * 【使用示例】
     * Map<String, Object> claims = new HashMap<>();
     * claims.put("empId", 1L);
     * String token = JwtUtil.createJWT("mySecretKey", 7200000, claims);
     */
    public static String createJWT(String secretKey, long ttlMillis, Map<String, Object> claims) {
        
        // ========== 第1步：选择签名算法 ==========
        // HS256 = HMAC-SHA256，对称加密算法
        // 其他选项：HS384、HS512、RS256（非对称）
        SignatureAlgorithm signatureAlgorithm = SignatureAlgorithm.HS256;

        // ========== 第2步：计算过期时间 ==========
        // 当前时间 + 有效期 = 过期时间点
        long expMillis = System.currentTimeMillis() + ttlMillis;
        Date exp = new Date(expMillis);
        
        // 配置文件示例 (application.yml):
        // sky:
        //   jwt:
        //     admin-secret-key: itcast  # 密钥
        //     admin-ttl: 7200000        # 2小时
        //     admin-token-name: token   # 请求头名称

        // ========== 第3步：构建JWT ==========
        JwtBuilder builder = Jwts.builder()
                // 设置自定义数据（Payload部分）
                // 注意：setClaims必须在其他set方法之前调用，否则会覆盖
                .setClaims(claims)
                
                // 设置签名算法和密钥
                // 密钥转为字节数组，使用UTF-8编码
                .signWith(signatureAlgorithm, secretKey.getBytes(StandardCharsets.UTF_8))
                
                // 设置过期时间
                // 解析时如果当前时间 > exp，会抛出ExpiredJwtException
                .setExpiration(exp);
        
        // 【可选的标准声明】
        // .setId(jwtId)           // JWT唯一标识
        // .setSubject(subject)    // 主题（如用户名）
        // .setIssuedAt(now)       // 签发时间
        // .setIssuer(issuer)      // 签发者

        // ========== 第4步：生成最终的令牌字符串 ==========
        return builder.compact();
        // 返回格式：xxxxx.yyyyy.zzzzz
    }

    /**
     * 解析JWT令牌
     * 
     * @param secretKey  签名密钥（必须和生成时一致）
     * @param token      要解析的JWT字符串
     * @return           解析出的Claims（包含自定义数据）
     * 
     * 【可能抛出的异常】
     * - ExpiredJwtException: 令牌已过期
     * - SignatureException: 签名验证失败（密钥错误或令牌被篡改）
     * - MalformedJwtException: 令牌格式错误
     * - IllegalArgumentException: 令牌为空
     * 
     * 【使用示例】
     * try {
     *     Claims claims = JwtUtil.parseJWT("mySecretKey", token);
     *     Long empId = claims.get("empId", Long.class);
     * } catch (ExpiredJwtException e) {
     *     // 令牌过期处理
     * }
     */
    public static Claims parseJWT(String secretKey, String token) {
        
        // ========== 解析流程 ==========
        // 1. 将token按.分割为3部分
        // 2. 用密钥验证签名
        // 3. 检查是否过期
        // 4. 返回Payload数据
        
        Claims claims = Jwts.parser()
                // 设置签名密钥（用于验证签名）
                .setSigningKey(secretKey.getBytes(StandardCharsets.UTF_8))
                // 解析令牌
                .parseClaimsJws(token)
                // 获取Payload部分
                .getBody();
        
        return claims;
        
        // 【获取数据的方式】
        // claims.get("empId")                    → Object
        // claims.get("empId", Long.class)        → Long
        // claims.getExpiration()                 → Date（过期时间）
        // claims.getSubject()                    → String（主题）
    }
}

/**
 * ============================================================
 * 【安全性考虑】
 * ============================================================
 * 
 * 1. 密钥保护
 *    - 密钥不能硬编码在代码中
 *    - 使用配置文件或环境变量
 *    - 生产环境使用足够长的随机密钥
 * 
 * 2. 令牌过期
 *    - 设置合理的过期时间（如2小时）
 *    - 可配合刷新令牌机制延长登录状态
 * 
 * 3. 令牌存储（前端）
 *    - localStorage：持久存储，页面关闭后仍在
 *    - sessionStorage：会话存储，页面关闭后清除
 *    - Cookie (httpOnly)：防XSS，但需防CSRF
 * 
 * 4. 传输安全
 *    - 必须使用HTTPS传输
 *    - 令牌放在Authorization头或自定义头（如token）
 * 
 * 5. 令牌被盗处理
 *    - 无法直接"使令牌失效"（无状态特性）
 *    - 方案1：缩短过期时间
 *    - 方案2：服务端维护黑名单（Redis）
 *    - 方案3：刷新密钥（所有令牌失效）
 * 
 * ============================================================
 * 【JWT vs Session 对比】
 * ============================================================
 * 
 * | 对比项       | JWT                    | Session               |
 * |-------------|------------------------|----------------------|
 * | 存储位置     | 客户端                  | 服务端                |
 * | 服务端负担   | 无（每次解析验证）       | 需存储Session         |
 * | 扩展性       | 天然支持分布式           | 需Session共享方案     |
 * | 跨域        | 支持（放Header）         | 需配置CORS            |
 * | 安全        | 签名防篡改               | 依赖Cookie安全        |
 * | 主动失效     | 困难（需黑名单）          | 删除Session即可       |
 * | 移动端      | 友好                    | Cookie支持有限        |
 * 
 * 适用场景：
 * - JWT：前后端分离、移动端、微服务
 * - Session：传统Web应用、需要主动踢人
 */



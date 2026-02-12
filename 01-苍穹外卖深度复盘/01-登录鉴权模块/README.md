# 🔐 登录鉴权模块深度复盘

## 📋 模块概览

| 项目 | 说明 |
|------|------|
| **功能** | 员工登录认证、JWT令牌生成与校验、权限拦截 |
| **技术栈** | Spring Boot + JWT + BCrypt + 拦截器 |
| **核心文件** | EmployeeController、EmployeeServiceImpl、JwtTokenAdminInterceptor |
| **设计模式** | 分层架构、拦截器模式、ThreadLocal传参 |

---

## 🔄 登录流程时序图

```
┌──────────┐     ┌────────────┐     ┌───────────────┐     ┌──────────────┐     ┌────────────┐
│  前端    │     │ Controller │     │ GlobalHandler │     │   Service    │     │   Mapper   │
└────┬─────┘     └──────┬─────┘     └───────┬───────┘     └──────┬───────┘     └──────┬─────┘
     │                  │                   │                    │                    │
     │ POST /login      │                   │                    │                    │
     │ {username,pwd}   │                   │                    │                    │
     │─────────────────>│                   │                    │                    │
     │                  │                   │                    │                    │
     │                  │ 1.@Valid校验DTO   │                    │                    │
     │                  │────────┐          │                    │                    │
     │                  │        │          │                    │                    │
     │                  │<───────┘          │                    │                    │
     │                  │                   │                    │                    │
     │                  │ [校验失败?]───────>│ 返回40000          │                    │
     │                  │                   │──────────────────────────────────────────>
     │                  │                   │                    │                    │
     │                  │ 2.调用Service.login()                  │                    │
     │                  │───────────────────────────────────────>│                    │
     │                  │                   │                    │                    │
     │                  │                   │                    │ 3.查询用户         │
     │                  │                   │                    │───────────────────>│
     │                  │                   │                    │<───────────────────│
     │                  │                   │                    │                    │
     │                  │                   │                    │ 4.BCrypt校验密码   │
     │                  │                   │                    │────────┐           │
     │                  │                   │                    │        │           │
     │                  │                   │                    │<───────┘           │
     │                  │                   │                    │                    │
     │                  │                   │ [密码错误?]────────>│ throw PasswordError│
     │                  │                   │<───────────────────│                    │
     │                  │                   │ 返回41001          │                    │
     │                  │                   │                    │                    │
     │                  │                   │                    │ 5.检查账号状态     │
     │                  │                   │                    │────────┐           │
     │                  │                   │                    │<───────┘           │
     │                  │                   │                    │                    │
     │                  │<───────────────────────────────────────│ 返回Employee对象   │
     │                  │                   │                    │                    │
     │                  │ 6.生成JWT令牌     │                    │                    │
     │                  │────────┐          │                    │                    │
     │                  │        │          │                    │                    │
     │                  │<───────┘          │                    │                    │
     │                  │                   │                    │                    │
     │ 7.返回token      │                   │                    │                    │
     │<─────────────────│                   │                    │                    │
     │                  │                   │                    │                    │
```

---

## 🏗️ 核心代码分析

### 1️⃣ 请求入口层 - Controller

**文件**: `EmployeeController.java`

```java
@PostMapping("/login")
public Result<EmployeeLoginVO> login(@Valid @RequestBody EmployeeLoginDTO employeeLoginDTO) {
    // @Valid: 触发DTO中的参数校验注解
    // @RequestBody: 接收JSON格式请求体
    
    // 调用Service层进行登录验证
    Employee employee = employeeService.login(employeeLoginDTO);
    
    // 登录成功后，生成JWT令牌
    Map<String, Object> claims = new HashMap<>();
    claims.put(JwtClaimsConstant.EMP_ID, employee.getId());  // 将用户ID放入令牌
    String token = JwtUtil.createJWT(
            jwtProperties.getAdminSecretKey(),  // 签名密钥
            jwtProperties.getAdminTtl(),        // 过期时间
            claims);                            // 自定义数据
    
    // 构建返回对象
    EmployeeLoginVO vo = EmployeeLoginVO.builder()
            .id(employee.getId())
            .userName(employee.getUsername())
            .name(employee.getName())
            .token(token)  // 令牌返回给前端
            .build();
    
    return Result.success(vo);
}
```

**🤔 思考题**:
1. 为什么要用 `@Valid` 而不是在Service层手动校验？
   > 答：关注点分离。Controller负责参数校验，Service负责业务逻辑。

2. 为什么用JWT而不是Session？
   > 答：无状态、易于水平扩展、适合前后端分离架构。

---

### 2️⃣ 业务逻辑层 - Service

**文件**: `EmployeeServiceImpl.java`

```java
public Employee login(EmployeeLoginDTO employeeLoginDTO) {
    String username = employeeLoginDTO.getUsername();
    String password = employeeLoginDTO.getPassword();

    // 第一步：根据用户名查询数据库
    Employee employee = employeeMapper.getByUsername(username);

    // 第二步：账号不存在检查
    if (employee == null) {
        throw new AccountNotFoundException(MessageConstant.ACCOUNT_NOT_FOUND);
        // 抛出自定义异常，由GlobalExceptionHandler捕获，返回40401
    }

    // 第三步：密码校验（使用BCrypt）
    // ⚠️ 重点：不是直接比较字符串，而是用BCrypt的matches方法
    if (!passwordEncoder.matches(password, employee.getPassword())) {
        throw new PasswordErrorException(MessageConstant.PASSWORD_ERROR);
        // 返回41001
    }

    // 第四步：检查账号状态
    if (employee.getStatus() == StatusConstant.DISABLE) {
        throw new AccountLockedException(MessageConstant.ACCOUNT_LOCKED);
        // 返回40302
    }

    // 第五步：验证通过，返回用户实体
    return employee;
}
```

**🔑 关键知识点**:

| 知识点 | 说明 |
|--------|------|
| **BCrypt** | 不可逆加密，每次加密结果不同（加盐），但matches可以比对 |
| **异常驱动** | 用异常表达业务错误，而非返回null或错误码 |
| **分层职责** | Service只处理业务逻辑，不关心HTTP响应格式 |

---

### 3️⃣ JWT令牌工具类

**文件**: `JwtUtil.java`

```java
// 生成JWT令牌
public static String createJWT(String secretKey, long ttlMillis, Map<String, Object> claims) {
    SignatureAlgorithm signatureAlgorithm = SignatureAlgorithm.HS256;  // 签名算法
    
    long expMillis = System.currentTimeMillis() + ttlMillis;  // 计算过期时间
    Date exp = new Date(expMillis);

    JwtBuilder builder = Jwts.builder()
            .setClaims(claims)           // 自定义数据（如userId）
            .signWith(signatureAlgorithm, secretKey.getBytes())  // 签名
            .setExpiration(exp);         // 过期时间

    return builder.compact();  // 生成最终的令牌字符串
}

// 解析JWT令牌
public static Claims parseJWT(String secretKey, String token) {
    Claims claims = Jwts.parser()
            .setSigningKey(secretKey.getBytes())
            .parseClaimsJws(token)
            .getBody();
    return claims;
}
```

**📦 JWT结构**:
```
eyJhbGciOiJIUzI1NiJ9.eyJlbXBJZCI6MX0.xxxxxx
       Header         .    Payload      . Signature
```

---

### 4️⃣ 令牌校验拦截器

**文件**: `JwtTokenAdminInterceptor.java`

```java
@Override
public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    // 1. 获取请求头中的token
    String token = request.getHeader(jwtProperties.getAdminTokenName());

    // 2. 令牌为空 → 返回40100
    if (token == null || token.isEmpty()) {
        writeErrorResponse(response, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
        return false;  // 拦截请求
    }

    try {
        // 3. 解析令牌
        Claims claims = JwtUtil.parseJWT(jwtProperties.getAdminSecretKey(), token);
        Long empId = Long.valueOf(claims.get(JwtClaimsConstant.EMP_ID).toString());
        
        // 4. 将用户ID存入ThreadLocal（供后续业务使用）
        BaseContext.setCurrentId(empId);
        
        return true;  // 放行
        
    } catch (ExpiredJwtException ex) {
        // Token过期 → 返回40101
        writeErrorResponse(response, ErrorCode.TOKEN_EXPIRED_ERROR, "登录已过期");
        return false;
        
    } catch (SignatureException ex) {
        // 签名错误（伪造token） → 返回40102
        writeErrorResponse(response, ErrorCode.TOKEN_INVALID_ERROR, "登录凭证被篡改");
        return false;
    }
}

@Override
public void afterCompletion(...) {
    // ⚠️ 重要：请求完成后清理ThreadLocal，防止内存泄漏
    BaseContext.removeCurrentId();
}
```

---

### 5️⃣ ThreadLocal 用户上下文

**文件**: `BaseContext.java`

```java
public class BaseContext {
    // 线程隔离的变量，每个线程有自己独立的副本
    public static ThreadLocal<Long> threadLocal = new ThreadLocal<>();

    public static void setCurrentId(Long id) {
        threadLocal.set(id);  // 存入当前线程的用户ID
    }

    public static Long getCurrentId() {
        return threadLocal.get();  // 获取当前线程的用户ID
    }

    public static void removeCurrentId() {
        threadLocal.remove();  // ⚠️ 必须清理，否则会内存泄漏！
    }
}
```

**🧠 ThreadLocal原理图**:
```
┌─────────────────────────────────────────────────────────────┐
│                        JVM 内存                              │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐       │
│  │   线程1      │  │   线程2      │  │   线程3      │       │
│  │ ┌──────────┐ │  │ ┌──────────┐ │  │ ┌──────────┐ │       │
│  │ │userId=1  │ │  │ │userId=5  │ │  │ │userId=10 │ │       │
│  │ └──────────┘ │  │ └──────────┘ │  │ └──────────┘ │       │
│  └──────────────┘  └──────────────┘  └──────────────┘       │
│        ↑                 ↑                 ↑                │
│    ThreadLocal       ThreadLocal       ThreadLocal          │
│    (同一个变量，不同线程存的值不同)                           │
└─────────────────────────────────────────────────────────────┘
```

---

## 📊 错误码设计

| 场景 | 错误码 | 错误信息 | 触发条件 |
|------|--------|---------|---------|
| 参数校验失败 | 40000 | 具体字段错误 | @Valid校验不通过 |
| 未登录 | 40100 | 请先登录 | 未携带token |
| Token过期 | 40101 | 登录已过期 | JWT超过有效期 |
| Token无效 | 40102 | 无效的登录凭证 | JWT签名错误 |
| 账号不存在 | 40401 | 账号不存在 | 用户名查询为空 |
| 账号锁定 | 40302 | 账号已被锁定 | status=0 |
| 密码错误 | 41001 | 密码错误 | BCrypt比对失败 |
| 系统异常 | 50000 | 系统繁忙 | 未捕获的异常 |

---

## 🏆 设计亮点总结

### ✅ 1. 分层架构清晰
```
Controller (参数校验 + 结果封装)
    ↓
Service (业务逻辑 + 异常驱动)
    ↓
Mapper (数据访问)
```

### ✅ 2. 统一异常处理
```java
@RestControllerAdvice  // 全局异常拦截
public class GlobalExceptionHandler {
    @ExceptionHandler(PasswordErrorException.class)
    public Result handlePasswordError(PasswordErrorException ex) {
        return Result.error(ErrorCode.PASSWORD_ERROR, ex.getMessage());
    }
}
```

### ✅ 3. 安全性考虑
- **密码加密**: BCrypt不可逆加密存储
- **令牌签名**: HS256算法防伪造
- **令牌过期**: 设置TTL防止永久有效
- **ThreadLocal清理**: 防止内存泄漏

### ✅ 4. 可扩展性
- 多端登录: JwtProperties支持admin/user两套配置
- 错误码规范: 4xxxx客户端错误，5xxxx服务端错误

---

## 🎯 面试高频问题

### Q1: JWT和Session的区别？
| 对比项 | JWT | Session |
|--------|-----|---------|
| 存储位置 | 客户端 | 服务端 |
| 扩展性 | 无状态，易水平扩展 | 需要Session共享 |
| 安全性 | 签名防篡改 | 需防CSRF |
| 性能 | 每次解析令牌 | 查询Session存储 |

### Q2: 为什么用BCrypt而不是MD5？
- MD5是哈希算法，相同密码相同结果，可被彩虹表破解
- BCrypt自带盐值，相同密码每次加密结果不同，更安全

### Q3: ThreadLocal会内存泄漏吗？
会！如果不手动remove，在使用线程池时，线程复用会导致旧数据残留。
解决：在拦截器afterCompletion中调用`BaseContext.removeCurrentId()`

### Q4: 令牌被盗怎么办？
- 设置较短过期时间
- 支持用户主动注销（服务端维护黑名单）
- 配合HTTPS传输

---

## 📁 相关文件索引

```
sky-server/
├── controller/admin/EmployeeController.java   # 登录入口
├── service/impl/EmployeeServiceImpl.java      # 登录业务逻辑
├── interceptor/JwtTokenAdminInterceptor.java  # Token拦截器
└── handler/GlobalExceptionHandler.java        # 全局异常处理

sky-common/
├── utils/JwtUtil.java                         # JWT工具类
├── context/BaseContext.java                   # ThreadLocal用户上下文
├── constant/ErrorCode.java                    # 错误码枚举
└── properties/JwtProperties.java              # JWT配置

sky-pojo/
├── dto/EmployeeLoginDTO.java                  # 登录请求参数
└── vo/EmployeeLoginVO.java                    # 登录响应结果
```

---

**更新日期**: 2026-01-29  
**版本**: v2.0 (增加统一错误码体系)


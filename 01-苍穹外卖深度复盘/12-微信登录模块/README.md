# 🔐 微信登录模块深度复盘

> 用户端通过微信小程序授权码(code)进行登录，后端调用微信API获取openid，实现自动注册+登录
>
> **新增**：用户退出接口 — 将JWT令牌加入Redis黑名单使其立即失效

---

## 📁 涉及文件

| 层级 | 文件 | 说明 |
|------|------|------|
| Controller | `user/UserController.java` | 用户端登录 + **退出**接口 |
| Service | `UserService.java` | 登录服务接口 |
| ServiceImpl | `UserServiceImpl.java` | 微信登录核心逻辑 |
| Mapper | `UserMapper.java` | 用户数据库操作 |
| Mapper XML | `UserMapper.xml` | 插入用户、统计查询 |
| Entity | `User.java` | 用户实体 |
| DTO | `UserLoginDTO.java` | 登录参数（code） |
| VO | `UserLoginVO.java` | 登录结果（id, openid, token） |
| Config | `WeChatProperties.java` | 微信配置属性 |
| Utils | `HttpClientUtil.java` | HTTP请求工具类 |
| Utils | `JwtUtil.java` | JWT令牌工具类 |
| Interceptor | `JwtTokenUserInterceptor.java` | 用户端JWT校验 + **黑名单检查** |

---

## 🔄 数据流转图

```
小程序前端
    │
    │ 1. wx.login() 获取授权码code
    ▼
UserController.login()
    │
    │ 2. 调用Service
    ▼
UserServiceImpl.wxLogin()
    │
    │ 3. getOpenid(code) → HttpClientUtil.doGet()
    │    → 微信API: /sns/jscode2session
    │    → 返回 openid
    ▼
    │ 4. userMapper.selectByOpenid(openid)
    │    → 用户存在? 直接返回
    │    → 用户不存在? 自动注册(insert)
    ▼
UserController
    │
    │ 5. JwtUtil.createJWT() → 生成用户端JWT令牌
    ▼
返回 UserLoginVO (id, openid, token)
```

---

## 🔑 核心知识点

### 1. 微信小程序登录流程
```
前端 wx.login()  →  获得临时code  →  发送给后端
                                        ↓
后端收到code  →  调用微信API  →  换取openid+session_key
                                        ↓
                openid唯一标识用户  →  查库/注册  →  生成JWT  →  返回前端
```

### 2. 微信API调用
- **接口**: `https://api.weixin.qq.com/sns/jscode2session`
- **参数**: appid, secret, js_code, grant_type=authorization_code
- **返回**: openid, session_key, errcode, errmsg

### 3. JWT双套体系
| 对比 | 管理端JWT | 用户端JWT |
|------|----------|----------|
| 密钥 | `adminSecretKey` | `userSecretKey` |
| 有效期 | `adminTtl` | `userTtl` |
| Claims | `EMP_ID` | `USER_ID` |
| 拦截器 | `JwtTokenAdminInterceptor` | `JwtTokenUserInterceptor` |

### 4. 自动注册机制
```java
User user = userMapper.selectByOpenid(openid);
if (user == null) {
    // 新用户 → 自动注册（只设openid和createTime）
    user = User.builder()
            .openid(openid)
            .createTime(LocalDateTime.now())
            .build();
    userMapper.insert(user);
}
```

---

## 🎤 面试话术

### Q: 微信小程序登录流程是怎样的？
**A**: 分三步：
1. **前端**调用 `wx.login()` 获取临时授权码 code
2. **后端**收到 code 后，携带 appid 和 secret 调用微信的 `/sns/jscode2session` 接口，换取用户的 openid
3. 后端根据 openid 查询用户表，**新用户自动注册**，老用户直接登录，然后生成 JWT 令牌返回前端

### Q: 为什么不能在前端直接调微信API？
**A**: 因为调用微信 API 需要 **appid 和 secret**，这是敏感凭证。如果放在前端，任何人都可以通过反编译小程序获取到，造成安全风险。所以必须在后端调用。

### Q: 用户端和管理端的JWT有什么区别？
**A**: 使用**两套独立的密钥和配置**：
- 管理端用 `adminSecretKey`，Claims 中存 `EMP_ID`
- 用户端用 `userSecretKey`，Claims 中存 `USER_ID`
- 各自有独立的拦截器进行校验，互不影响

### Q: 如果微信API调用失败怎么办？
**A**: 改进后做了三层防御：
1. **HTTP请求异常** → try-catch 捕获网络错误，返回友好提示
2. **微信返回errcode** → 校验 errcode 是否为0，非0则携带 errmsg 抛出异常
3. **openid为空** → 兜底检查，防止极端情况

---

## 🚪 用户退出（新增）

### 退出流程

```
用户点击退出
    │
    │ 1. POST /user/user/logout（携带Token）
    ▼
UserController.logout()
    │
    │ 2. 解析Token获取过期时间
    │ 3. 将Token加入Redis黑名单（KEY: token:blacklist:{token}）
    │ 4. 设置Redis过期时间 = Token剩余有效期
    ▼
返回成功
    │
    │ 5. 前端清除本地存储的Token
    ▼
退出完成（Token立即失效）
```

### 核心代码

```java
@PostMapping("/logout")
@ApiOperation("用户退出")
public Result<String> logout(HttpServletRequest request) {
    String token = request.getHeader(jwtProperties.getUserTokenName());
    if (token != null && !token.isEmpty()) {
        try {
            Claims claims = JwtUtil.parseJWT(jwtProperties.getUserSecretKey(), token);
            long expireTime = claims.getExpiration().getTime() - System.currentTimeMillis();
            if (expireTime > 0) {
                // Token加入Redis黑名单，过期时间=Token剩余有效期
                redisTemplate.opsForValue().set(
                        TOKEN_BLACKLIST_PREFIX + token, "1",
                        expireTime, TimeUnit.MILLISECONDS);
            }
        } catch (Exception e) {
            // Token已过期或无效，无需加入黑名单
        }
    }
    return Result.success();
}
```

### 拦截器黑名单校验

```java
// JwtTokenUserInterceptor.preHandle()
Boolean isBlacklisted = redisTemplate.hasKey(TOKEN_BLACKLIST_PREFIX + token);
if (Boolean.TRUE.equals(isBlacklisted)) {
    log.warn("用户端Token已被注销（在黑名单中）");
    response.setStatus(401);
    return false;
}
```

### 为什么用Redis黑名单而不是直接前端清Token？

| 方案 | 安全性 | 实现复杂度 | 说明 |
|------|:---:|:---:|------|
| 仅前端清Token | ⚠️ 低 | 低 | Token被窃取后仍可使用到过期 |
| Redis黑名单 | ✅ 高 | 中 | Token退出后立即失效，即使被窃取也无法使用 |

### Q: 黑名单会不会越来越大？
**A**: 不会。每个黑名单KEY的过期时间等于Token剩余有效期，Token过期后Redis自动删除，不需要手动清理。

---

## 📡 API设计

### POST /user/user/login - 微信登录
**请求体**:
```json
{
    "code": "微信授权码"
}
```

**成功响应**:
```json
{
    "code": 1,
    "msg": "操作成功",
    "data": {
        "id": 1,
        "openid": "oXxxxxxxxxxxxx",
        "token": "eyJhbGciOiJIUzI1NiJ9..."
    }
}
```

**失败响应**:
```json
{
    "code": 41501,
    "msg": "微信授权码不能为空"
}
```

### POST /user/user/logout - 用户退出（新增）

**请求头**:
```
authentication: <用户端JWT Token>
```

**成功响应**:
```json
{
    "code": 1,
    "msg": "操作成功"
}
```

> 退出后使用相同Token访问其他接口将返回401

---

**更新日期**: 2026-02-12


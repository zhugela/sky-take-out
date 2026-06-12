# 🍜 苍穹外卖（Sky Take-out）

> 基于 Spring Boot + MyBatis + Redis 的企业级外卖点餐系统，含管理端与用户端（小程序）双端。

本仓库为"苍穹外卖"项目学习复盘的源码实现，包含完整的业务模块（员工管理、菜品/套餐管理、订单管理、购物车、数据统计、微信登录等），并带有详细的模块复盘文档与改进点分析。

---

## 📁 项目结构

```
workspace/
├── sky-common/                 # 公共模块（工具类、常量、异常、JWT等）
├── sky-pojo/                   # 实体模块（Entity / DTO / VO）
├── sky-server/                 # 服务端（Controller/Service/Mapper/配置）
│   └── src/main/resources/
│       ├── mapper/             # MyBatis XML 映射文件
│       ├── application.yml     # 主配置文件
│       └── application-local.yml.example
├── 01-苍穹外卖深度复盘/          # 各模块复盘文档（README + 改进点 + 测试步骤）
├── 讲义/                        # 官方课程讲义（day01-day07）
└── pom.xml                     # Maven 父工程
```

### Maven 模块一览

| 模块 | 职责 |
|------|------|
| `sky-common` | JWT 工具、BCrypt、OSS 工具、异常体系、常量、Result 封装 |
| `sky-pojo`   | Entity/DTO/VO（Category、Dish、Setmeal、Orders、User 等） |
| `sky-server` | Spring Boot 启动工程，承载 Controller/Service/Mapper/WebSocket/定时任务 |

---

## 🛠 技术栈

| 分类 | 技术 | 版本 / 说明 |
|------|------|------------|
| 基础框架 | Spring Boot | 2.7.3 |
| ORM | MyBatis + PageHelper | mybatis-spring-boot-starter 2.2.0 |
| 数据库 | MySQL 8.x + Druid | `sky_take_out` 库 |
| 缓存 | Redis（Lettuce 连接池） | Spring Boot Data Redis |
| 缓存注解 | Spring Cache | `@Cacheable / @CacheEvict` |
| 认证 | JWT（jjwt 0.9.1） + BCrypt | 管理端/用户端双套 token 体系 |
| 文件上传 | 阿里云 OSS | aliyun-sdk-oss 3.10.2 |
| 用户登录 | 微信小程序（code2session） |  |
| 支付 | 微信支付 V3 | wechatpay-apache-httpclient |
| 实时通信 | WebSocket | 来单提醒 / 催单 |
| 定时任务 | Spring Task | 自动处理超时订单 |
| 文档 | Knife4j（Swagger2） | 3.0.2 |
| Excel 导出 | Apache POI | 3.16 |
| AOP | AspectJ | 公共字段自动填充（createTime/updateTime/createUser/updateUser） |
| 工具 | Lombok、FastJSON、Commons-Lang |  |

---

## 🚀 快速开始

### 1. 环境要求

- JDK **8** 或 **11**
- Maven **3.6+**
- MySQL **8.0+**（5.7 也可，但 driver 需换成 `com.mysql.jdbc.Driver`）
- Redis **5.0+**
- IDE：推荐 IntelliJ IDEA

### 2. 数据库初始化

1. 登录 MySQL，创建数据库：

   ```sql
   CREATE DATABASE IF NOT EXISTS sky_take_out DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
   ```

2. 导入官方提供的建表 SQL（表结构 + 初始数据，可参考 `讲义/` 目录）。
3. 可选：`sky-server/src/main/resources/db/login_log.sql` 为新增的登录日志表。

### 3. 配置文件

主配置：`sky-server/src/main/resources/application.yml`

主要需要关注的内容：

- **数据库账号密码**（默认 `root / liang`，请按需修改）
- **Redis 连接**（默认 `localhost:6379`，密码 `123456`，database `2`）
- **JWT 密钥**（`admin-secret-key` / `user-secret-key`）
- **阿里云 OSS / 微信配置**：推荐用 **环境变量** 注入，不建议硬编码：

  ```bash
  export ALIOSS_ENDPOINT=oss-cn-beijing.aliyuncs.com
  export ALIOSS_ACCESS_KEY_ID=你的accessKeyId
  export ALIOSS_ACCESS_KEY_SECRET=你的accessKeySecret
  export ALIOSS_BUCKET_NAME=你的bucket
  export WX_APPID=你的小程序appid
  export WX_SECRET=你的小程序secret
  ```

也可复制一份 `application-local.yml.example` → `application-local.yml`，并把 `application.yml` 中的 `profiles.active` 改为 `local` 进行本地开发。

### 4. 启动

```bash
# 方式 1：命令行
cd /workspace
mvn clean install -DskipTests
cd sky-server
mvn spring-boot:run

# 方式 2：IDEA
# 直接运行 com.sky.SkyApplication
```

服务默认启动在 `http://localhost:8080`。

### 5. 接口文档（Knife4j）

启动后访问：

- 文档地址：`http://localhost:8080/doc.html`
- Swagger UI：`http://localhost:8080/v2/api-docs?group=管理端接口` / `用户端接口`

---

## 📦 模块概览

> 每个模块都附带独立的 README / 改进点分析 / 测试步骤，位置在 `01-苍穹外卖深度复盘/` 下。

### 管理端（Admin）模块

| # | 模块 | 关键能力 |
|---|------|---------|
| 01 | 登录鉴权 | JWT 签发/校验、BCrypt 密码、ThreadLocal 保存当前用户、错误码体系 |
| 02 | 员工管理 | 新增、编辑、启用/禁用、分页查询、AOP 公共字段自动填充 |
| 03 | 分类管理 | 分类 CRUD、删除前关联菜品/套餐校验、按类型查询 |
| 04 | 套餐管理 | 套餐-菜品多对多关联、起售/停售、Spring Cache 缓存 |
| 05 | 菜品管理 | 菜品-口味一对多、起售/停售级联、Redis 手动缓存、图片上传 |
| 06 | 店铺状态（管理端） | Redis 存储、参数校验（`@Min/@Max`）、操作日志审计 |
| 07 | 工作台 | 营业额、订单、菜品、套餐概览，Map 动态 SQL 聚合 |
| 08 | 订单管理（管理端） | 搜索、状态统计、接单/拒单/派送/完成、WebSocket 来单提醒 |
| 10 | 数据统计 | 营业额/订单/用户/销量 Top10 报表、Apache POI Excel 导出 |

### 用户端（User / 小程序）模块

| # | 模块 | 关键能力 |
|---|------|---------|
| 12 | 微信登录 + 退出 | code 换 openid、自动注册、JWT、Redis Token 黑名单 |
| 13 | 商品浏览 | 分类 + 菜品 + 套餐、Redis 手动缓存 vs Spring Cache |
| 14 | 地址簿管理 | CRUD、默认地址、IDOR（越权访问）防护 |
| 09 | 购物车管理 | 添加、增减、清空、口味合并、状态校验 |
| 15 | 订单管理（用户端） | 下单事务、微信支付、历史订单、取消、催单、再来一单、支付回调幂等 |
| 16 | 店铺状态（用户端） | 只读公开接口、Redis 空值防御（NPE 修复） |

### 公共模块

| # | 模块 | 关键能力 |
|---|------|---------|
| 11 | 文件上传 | 阿里云 OSS、UUID 重命名、`@ConfigurationProperties` 自动装配 |

完整的模块文档请见 [01-苍穹外卖深度复盘/README.md](./01-苍穹外卖深度复盘/README.md)。

---

## 🎯 核心设计亮点

1. **双端 JWT 体系**：管理端与用户端使用不同的 secret、token name、TTL，两套拦截器 (`JwtTokenAdminInterceptor` / `JwtTokenUserInterceptor`) 独立处理。
2. **AOP 自动填充**：`AutoFillAspect` 通过 `@AutoFill` 注解统一注入 `createTime / updateTime / createUser / updateUser`，避免重复代码。
3. **统一异常处理**：`GlobalExceptionHandler` 统一捕获 `BaseException` 及其子类，返回标准 `Result` 结构。
4. **缓存策略混合**：
   - Redis 手动缓存（菜品列表、店铺状态）
   - Spring Cache 注解（套餐列表）
   - 缓存一致性在对应模块中有详细说明。
5. **订单状态机 + 定时任务**：接单/拒单/派送/完成/取消 全流程状态管理，`OrderTask` 定时自动处理"待付款超时"与"派送中自动完成"。
6. **WebSocket 实时推送**：来单提醒 + 用户催单。
7. **支付回调幂等**：`PayNotifyController` 对微信支付 V3 回调做签名校验 + 订单状态幂等处理。
8. **IDOR 越权防护**：地址簿、用户端订单等接口在查询/修改前都会校验 `userId` 归属。

---

## 🔐 安全说明

- **密钥/Token 不提交**：OSS / 微信 / JWT Secret 等敏感配置均通过 **环境变量** 注入，不在代码中硬编码。
- **密码加密**：员工密码统一使用 `BCryptPasswordEncoder`（强度 10）。
- **Token 退出**：用户端 logout 通过 Redis 黑名单 + TTL 判断，防止已退出 token 被滥用。
- **密码找回**：如在生产环境部署，需增加速率限制、短信验证、审计日志等安全措施。

---

## 📚 学习路线与复盘文档

本项目同时是学习复盘仓库，**每个模块都有三份文档**：

```
01-苍穹外卖深度复盘/
└── XX-模块名/
    ├── README.md          # 模块概览与核心流程
    ├── 改进点分析.md        # 相比初始版本的改进 / BUG 修复
    └── 测试步骤.md          # 接口测试用例（cURL / Apifox 示例）
```

例如：

- 登录模块：[01-苍穹外卖深度复盘/01-登录鉴权模块/README.md](./01-苍穹外卖深度复盘/01-登录鉴权模块/README.md)
- 订单管理（用户端）：[01-苍穹外卖深度复盘/15-订单管理模块(用户端)/README.md](./01-苍穹外卖深度复盘/15-订单管理模块(用户端)/README.md)
- 店铺状态（用户端）：[01-苍穹外卖深度复盘/16-店铺状态管理模块(用户端)/README.md](./01-苍穹外卖深度复盘/16-店铺状态管理模块(用户端)/README.md)

完整目录索引请见 [01-苍穹外卖深度复盘/README.md](./01-苍穹外卖深度复盘/README.md)。

---

## 📄 常用接口速览

> 以下端口/Host 以本地默认 `http://localhost:8080` 为准。

### 管理端

| 功能 | 方法 | 路径 |
|------|------|------|
| 员工登录 | POST | `/admin/employee/login` |
| 员工退出 | POST | `/admin/employee/logout` |
| 员工分页 | GET  | `/admin/employee/page` |
| 分类分页 | GET  | `/admin/category/page` |
| 套餐分页   | GET  | `/admin/setmeal/page` |
| 菜品分页   | GET  | `/admin/dish/page` |
| 店铺状态设置 | PUT | `/admin/shop/{status}` |
| 店铺状态查询 | GET | `/admin/shop/status` |
| 工作台概览   | GET | `/admin/workspace/businessData` |
| 订单搜索     | GET | `/admin/order/conditionSearch` |
| 订单统计     | GET | `/admin/order/statistics` |
| 接单         | PUT | `/admin/order/confirm` |
| 拒单         | PUT | `/admin/order/rejection` |
| 派送         | PUT | `/admin/order/delivery` |
| 完成         | PUT | `/admin/order/complete` |
| Excel 导出   | GET | `/admin/report/export` |

### 用户端

| 功能 | 方法 | 路径 |
|------|------|------|
| 微信登录     | POST | `/user/user/login` |
| 用户退出     | POST | `/user/user/logout` |
| 商品浏览     | GET  | `/user/dish/list` / `/user/setmeal/list` |
| 购物车添加   | POST | `/user/shoppingCart/add` |
| 购物车列表   | GET  | `/user/shoppingCart/list` |
| 购物车清空   | DELETE| `/user/shoppingCart/clean` |
| 地址簿列表   | GET  | `/user/addressBook/list` |
| 默认地址     | GET  | `/user/addressBook/default` |
| 用户下单     | POST | `/user/order/submit` |
| 订单支付     | PUT  | `/user/order/payment` |
| 历史订单     | GET  | `/user/order/historyOrders` |
| 订单详情     | GET  | `/user/order/{id}` |
| 订单取消     | PUT  | `/user/order/cancel/{id}` |
| 再来一单     | POST | `/user/order/repetition/{id}` |
| 催单         | GET  | `/user/order/reminder/{id}` |
| 店铺状态     | GET  | `/user/shop/status` |
| 文件上传     | POST | `/admin/common/upload` |

---

## 📖 许可证 / 使用说明

- 本仓库源码用于个人学习与复盘，遵循项目原始协议。
- 第三方依赖版权归各自作者所有。

---

**项目完成状态**：`16/16 模块 ✅`（管理端 + 用户端 + 公共模块）
**最后更新**：`2026-02-12`

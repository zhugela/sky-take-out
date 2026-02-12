# 📍 地址簿管理模块深度复盘

> 用户端地址簿CRUD，包括新增、修改、删除、查询、设置默认地址等功能

---

## 📁 涉及文件

| 层级 | 文件 | 说明 |
|------|------|------|
| Controller | `user/AddressBookController.java` | 地址簿接口（6个API） |
| Service | `AddressBookService.java` | 地址簿服务接口 |
| ServiceImpl | `AddressBookServiceImpl.java` | 地址簿业务逻辑 |
| Mapper | `AddressBookMapper.java` | 数据库操作接口 |
| Mapper XML | `AddressBookMapper.xml` | 动态SQL（list、update） |
| Entity | `AddressBook.java` | 地址实体 |

---

## 🔄 数据流转图

```
用户端小程序
    │
    ├─ GET    /list       → 查询所有地址（自动按userId过滤）
    ├─ POST   /           → 新增地址（收货人、手机号、详细地址必填）
    ├─ GET    /{id}       → 查询单个地址（含归属校验）
    ├─ PUT    /           → 修改地址（含归属校验）
    ├─ PUT    /default    → 设置默认地址（事务：先全部取消默认→再设置新默认）
    ├─ DELETE /{id}       → 删除地址（含归属校验）
    └─ GET    /default    → 查询默认地址
```

---

## 🔑 核心知识点

### 1. 地址簿表结构
```sql
CREATE TABLE address_book (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,          -- 关联用户
    consignee VARCHAR(50),            -- 收货人
    phone VARCHAR(11),                -- 手机号
    sex VARCHAR(2),                   -- 性别
    province_code VARCHAR(12),        -- 省
    province_name VARCHAR(32),
    city_code VARCHAR(12),            -- 市
    city_name VARCHAR(32),
    district_code VARCHAR(12),        -- 区
    district_name VARCHAR(32),
    detail VARCHAR(200),              -- 详细地址
    label VARCHAR(100),               -- 标签（家/公司/学校）
    is_default TINYINT DEFAULT 0      -- 是否默认 0否 1是
);
```

### 2. 设置默认地址（事务操作）
```java
@Transactional
public void setDefault(AddressBook addressBook) {
    // 1. 先将该用户所有地址设为非默认
    addressBook.setIsDefault(0);
    addressBook.setUserId(BaseContext.getCurrentId());
    addressBookMapper.updateIsDefaultByUserId(addressBook);
    
    // 2. 再将目标地址设为默认
    addressBook.setIsDefault(1);
    addressBookMapper.update(addressBook);
}
```
> 为什么用 @Transactional？因为两步操作必须原子性：如果第1步成功第2步失败，用户就没有默认地址了。

### 3. 动态SQL（MyBatis XML）
```xml
<!-- list查询：根据传入条件动态拼装WHERE -->
<select id="list" parameterType="AddressBook" resultType="AddressBook">
    select * from address_book
    <where>
        <if test="userId != null">and user_id = #{userId}</if>
        <if test="phone != null">and phone = #{phone}</if>
        <if test="isDefault != null">and is_default = #{isDefault}</if>
    </where>
</select>

<!-- update：动态SET，只更新传入的非null字段 -->
<update id="update" parameterType="addressBook">
    update address_book
    <set>
        <if test="consignee != null">consignee = #{consignee},</if>
        <if test="phone != null">phone = #{phone},</if>
        <!-- 省市区字段... -->
    </set>
    where id = #{id}
</update>
```

### 4. 归属校验（安全关键）
```
用户A的地址ID=1  →  用户B尝试 GET /{id}=1  →  被拦截
                                              ↓
                                   校验 address.userId != currentUserId
                                              ↓
                                   返回 41402 "无权操作该地址"
```

---

## 🎤 面试话术

### Q: 地址簿的默认地址是怎么设计的？
**A**: 使用了 `is_default` 字段（0非默认/1默认），设置默认地址时是**两步事务操作**：
1. 先把该用户所有地址的 `is_default` 设为0
2. 再把目标地址的 `is_default` 设为1

这两步用 `@Transactional` 保证原子性，避免出现"没有默认地址"或"多个默认地址"的中间状态。

### Q: 地址簿模块有什么安全问题？
**A**: 原始代码存在**越权访问**漏洞：用户A可以通过直接传入用户B的地址ID来查看、修改、删除别人的地址。改进方案是在每个涉及单条地址的操作中增加**归属校验**，检查地址的 `userId` 是否等于当前登录用户的ID。

### Q: 动态SQL的 `<where>` 和 `<set>` 有什么作用？
**A**: 
- `<where>` 自动处理第一个条件的 `AND`，避免生成 `WHERE AND ...` 的语法错误
- `<set>` 自动处理最后一个字段的逗号，避免生成 `SET field = value,` 的语法错误
- 两者都是 MyBatis 的智能标签，让动态SQL更加安全和简洁

### Q: 为什么update用动态SET而不是全量更新？
**A**: 动态SET只更新传入的非null字段，这样：
1. 前端可以只传需要修改的字段，不需要先查询完整数据再提交
2. 避免把其他字段误设为null
3. 减少不必要的数据库写入

---

## 📡 API设计

| 方法 | 路径 | 说明 | 归属校验 |
|------|------|------|----------|
| GET | /user/addressBook/list | 查询所有地址 | 自动按userId过滤 |
| POST | /user/addressBook | 新增地址 | 自动设置userId |
| GET | /user/addressBook/{id} | 查询单个地址 | ✅ |
| PUT | /user/addressBook | 修改地址 | ✅ |
| PUT | /user/addressBook/default | 设置默认地址 | ✅ |
| DELETE | /user/addressBook/{id} | 删除地址 | ✅ |
| GET | /user/addressBook/default | 查询默认地址 | 自动按userId过滤 |


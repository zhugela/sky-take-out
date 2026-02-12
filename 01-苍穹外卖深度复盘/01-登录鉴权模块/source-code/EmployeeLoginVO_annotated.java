/**
 * ============================================================
 * 文件: EmployeeLoginVO.java
 * 模块: 员工登录响应结果
 * 路径: sky-pojo/src/main/java/com/sky/vo/
 * ============================================================
 * 
 * 【VO设计原则】
 * VO (View Object) 用于封装返回给前端的数据
 * 
 * 1. 只包含前端需要的字段（不返回敏感信息如密码）
 * 2. 可以组合多个实体的字段
 * 3. 使用Builder模式便于构建
 * 
 * 【DTO vs VO vs Entity】
 * 
 * | 类型    | 用途               | 示例字段                     |
 * |--------|-------------------|----------------------------|
 * | DTO    | 接收请求参数        | username, password         |
 * | Entity | 对应数据库表        | id, username, password, status... |
 * | VO     | 返回响应数据        | id, userName, name, token  |
 * 
 * 数据流向：
 * 前端 → DTO → Service → Entity → DB
 * 前端 ← VO  ← Service ← Entity ← DB
 */
package com.sky.vo;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data                   // getter/setter
@Builder                // 建造者模式
@NoArgsConstructor      // 无参构造（反序列化需要）
@AllArgsConstructor     // 全参构造（Builder需要）
@ApiModel(description = "员工登录返回的数据格式")  // Swagger文档
public class EmployeeLoginVO implements Serializable {

    /**
     * 员工ID
     * 用于前端存储，后续请求可能需要
     */
    @ApiModelProperty("主键值")
    private Long id;

    /**
     * 用户名
     * 用于前端显示当前登录用户
     */
    @ApiModelProperty("用户名")
    private String userName;

    /**
     * 姓名
     * 用于前端显示欢迎语
     */
    @ApiModelProperty("姓名")
    private String name;

    /**
     * JWT令牌
     * 
     * 【重要】这是登录成功的核心返回值
     * 前端需要保存此令牌，后续所有请求都需要携带
     * 
     * 前端存储位置：
     * - localStorage.setItem('token', token)
     * - 或 sessionStorage
     * 
     * 后续请求携带方式：
     * headers: { 'token': 'xxx' }
     */
    @ApiModelProperty("jwt令牌")
    private String token;

}

/**
 * ============================================================
 * 【Builder模式使用示例】
 * ============================================================
 * 
 * // 链式调用构建对象
 * EmployeeLoginVO vo = EmployeeLoginVO.builder()
 *         .id(1L)
 *         .userName("admin")
 *         .name("管理员")
 *         .token("eyJhbGciOiJIUzI1NiJ9...")
 *         .build();
 * 
 * // 优点：
 * // 1. 可读性强，一眼看出设置了哪些字段
 * // 2. 参数顺序无关
 * // 3. 可以只设置部分字段
 * 
 * ============================================================
 * 【响应示例】
 * ============================================================
 * 
 * 成功响应：
 * {
 *     "code": 1,
 *     "msg": "操作成功",
 *     "data": {
 *         "id": 1,
 *         "userName": "admin",
 *         "name": "管理员",
 *         "token": "eyJhbGciOiJIUzI1NiJ9.eyJlbXBJZCI6MX0.xxxxxx"
 *     }
 * }
 * 
 * ============================================================
 * 【前端处理示例】
 * ============================================================
 * 
 * async login(username, password) {
 *     const res = await axios.post('/admin/employee/login', {
 *         username,
 *         password
 *     });
 *     
 *     if (res.code === 1) {
 *         // 存储token
 *         localStorage.setItem('token', res.data.token);
 *         // 存储用户信息
 *         localStorage.setItem('userInfo', JSON.stringify({
 *             id: res.data.id,
 *             userName: res.data.userName,
 *             name: res.data.name
 *         }));
 *         // 跳转首页
 *         router.push('/');
 *     }
 * }
 * 
 * ============================================================
 * 【安全注意事项】
 * ============================================================
 * 
 * ❌ 不要返回密码
 * ❌ 不要返回敏感权限信息
 * ❌ 不要返回内部错误堆栈
 * 
 * ✅ 只返回前端必需的字段
 * ✅ 令牌设置合理过期时间
 * ✅ 使用HTTPS传输
 */



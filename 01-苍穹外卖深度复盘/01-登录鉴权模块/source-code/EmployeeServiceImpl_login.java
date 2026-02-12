/**
 * ============================================================
 * 文件: EmployeeServiceImpl.java (登录相关方法提取)
 * 模块: 员工登录业务逻辑
 * 路径: sky-server/src/main/java/com/sky/service/impl/
 * ============================================================
 * 
 * 【职责】
 * 1. 根据用户名查询员工
 * 2. 校验密码（BCrypt比对）
 * 3. 检查账号状态
 * 4. 抛出业务异常（由全局异常处理器捕获）
 * 
 * 【设计原则】
 * - 异常驱动：用异常表达业务错误，而非返回错误码
 * - 单一职责：只处理业务逻辑，不关心HTTP响应格式
 */
package com.sky.service.impl;

import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.EmployeeLoginDTO;
import com.sky.entity.Employee;
import com.sky.exception.AccountLockedException;
import com.sky.exception.AccountNotFoundException;
import com.sky.exception.PasswordErrorException;
import com.sky.mapper.EmployeeMapper;
import com.sky.service.EmployeeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class EmployeeServiceImpl implements EmployeeService {

    @Autowired
    private EmployeeMapper employeeMapper;    // 数据访问层
    
    @Autowired
    private PasswordEncoder passwordEncoder;  // BCrypt密码编码器
    // 配置类: PasswordConfig.java
    // @Bean
    // public PasswordEncoder passwordEncoder() {
    //     return new BCryptPasswordEncoder();
    // }

    /**
     * 员工登录验证
     * 
     * 【业务流程】
     * 1. 查询员工 → 不存在抛AccountNotFoundException (40401)
     * 2. 校验密码 → 错误抛PasswordErrorException (41001)
     * 3. 检查状态 → 禁用抛AccountLockedException (40302)
     * 4. 返回员工实体
     * 
     * @param employeeLoginDTO 登录参数
     * @return 验证通过的员工实体
     * @throws AccountNotFoundException 账号不存在
     * @throws PasswordErrorException 密码错误
     * @throws AccountLockedException 账号被锁定
     */
    public Employee login(EmployeeLoginDTO employeeLoginDTO) {
        String username = employeeLoginDTO.getUsername();
        String password = employeeLoginDTO.getPassword();

        // ========== 第1步：根据用户名查询数据库 ==========
        Employee employee = employeeMapper.getByUsername(username);
        // SQL: SELECT * FROM employee WHERE username = #{username}

        // ========== 第2步：账号不存在检查 ==========
        if (employee == null) {
            // 抛出自定义异常
            throw new AccountNotFoundException(MessageConstant.ACCOUNT_NOT_FOUND);
            // 异常被GlobalExceptionHandler捕获，返回：
            // {"code": 40401, "msg": "账号不存在", "data": null}
        }

        // ========== 第3步：密码校验（使用BCrypt）==========
        // 【重点】BCrypt密码校验原理
        // 
        // 数据库存储的密码格式：$2a$10$xxxxx（BCrypt加密后的密文）
        // 
        // passwordEncoder.matches(明文密码, 密文密码)
        // 内部原理：
        // 1. 从密文中提取盐值
        // 2. 用相同盐值对明文加密
        // 3. 比较两个密文是否相同
        //
        // 为什么不能用 equals？
        // 因为BCrypt每次加密结果不同（盐值随机），必须用matches比对
        //
        if (!passwordEncoder.matches(password, employee.getPassword())) {
            throw new PasswordErrorException(MessageConstant.PASSWORD_ERROR);
            // 返回：{"code": 41001, "msg": "密码错误", "data": null}
        }
        
        // 【常见BUG】之前的错误写法：
        // ❌ employee.setPassword(passwordEncoder.encode(password));
        // 这是"设置密码"，不是"验证密码"！会导致任何密码都能登录

        // ========== 第4步：检查账号状态 ==========
        // StatusConstant.DISABLE = 0 (禁用)
        // StatusConstant.ENABLE = 1 (启用)
        if (employee.getStatus() == StatusConstant.DISABLE) {
            throw new AccountLockedException(MessageConstant.ACCOUNT_LOCKED);
            // 返回：{"code": 40302, "msg": "账号被锁定", "data": null}
        }

        // ========== 第5步：验证通过，返回员工实体 ==========
        return employee;
        // 不返回密码！Controller只需要id、username、name
    }
}

/**
 * ============================================================
 * 【扩展阅读】BCrypt vs MD5
 * ============================================================
 * 
 * | 对比项     | BCrypt                | MD5                    |
 * |-----------|----------------------|------------------------|
 * | 加盐      | 自动加盐，每次不同      | 需手动加盐              |
 * | 速度      | 故意设计慢（防暴力破解） | 快（设计用于校验完整性）  |
 * | 彩虹表    | 难以破解               | 容易被彩虹表攻击         |
 * | 存储格式   | $2a$10$xxxx（含盐值）  | 32位固定长度            |
 * 
 * BCrypt加密示例：
 * 明文：123456
 * 密文：$2a$10$N.7yVE6i8bMf/TDf6VZ8ROz5Kp3mE6xOEELxM2HmB5Bk3uZcBhZYe
 *       ↑   ↑   ↑
 *       |   |   └── 盐值 + 哈希结果
 *       |   └────── cost factor (加密强度)
 *       └────────── 算法标识 (2a = BCrypt)
 */



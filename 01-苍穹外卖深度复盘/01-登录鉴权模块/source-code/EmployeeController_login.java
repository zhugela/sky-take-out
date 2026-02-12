/**
 * ============================================================
 * 文件: EmployeeController.java (登录相关方法提取)
 * 模块: 员工登录认证
 * 路径: sky-server/src/main/java/com/sky/controller/admin/
 * ============================================================
 * 
 * 【职责】
 * 1. 接收前端HTTP请求
 * 2. 参数校验（通过@Valid触发）
 * 3. 调用Service处理业务
 * 4. 生成JWT令牌
 * 5. 封装统一响应格式
 * 
 * 【设计思考】
 * Q: 为什么不在Controller里直接操作数据库？
 * A: 分层架构原则 - Controller只负责"接收请求、返回响应"
 *    业务逻辑放Service，便于复用和测试
 */
package com.sky.controller.admin;

import com.sky.constant.JwtClaimsConstant;
import com.sky.dto.EmployeeLoginDTO;
import com.sky.entity.Employee;
import com.sky.properties.JwtProperties;
import com.sky.result.Result;
import com.sky.service.EmployeeService;
import com.sky.utils.JwtUtil;
import com.sky.vo.EmployeeLoginVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.HashMap;
import java.util.Map;

@RestController                         // 标记为REST控制器，返回JSON
@RequestMapping("/admin/employee")      // 请求路径前缀
@Slf4j                                  // Lombok注解，自动生成log对象
@Validated                              // 启用方法级别的参数校验
public class EmployeeController {

    @Autowired
    private EmployeeService employeeService;  // 依赖注入Service层
    
    @Autowired
    private JwtProperties jwtProperties;      // JWT配置（密钥、过期时间等）

    /**
     * 员工登录接口
     * 
     * 请求方式: POST
     * 请求路径: /admin/employee/login
     * 请求体示例: {"username": "admin", "password": "123456"}
     * 
     * @param employeeLoginDTO 登录参数（用户名、密码）
     * @return 登录结果（包含JWT令牌）
     */
    @PostMapping("/login")
    public Result<EmployeeLoginVO> login(
            @Valid                    // 【关键1】触发DTO中的校验注解
            @RequestBody              // 【关键2】从请求体解析JSON
            EmployeeLoginDTO employeeLoginDTO) {
        
        // ========== 第1步：日志记录（便于排查问题）==========
        log.info("员工登录：{}", employeeLoginDTO);
        // 注意：生产环境不要打印密码！这里只是示例

        // ========== 第2步：调用Service进行身份验证 ==========
        // 思考：为什么用Service而不是直接查数据库？
        // 答案：分层架构 + 事务控制 + 业务逻辑复用
        Employee employee = employeeService.login(employeeLoginDTO);
        // 如果验证失败，Service会抛异常，由GlobalExceptionHandler捕获

        // ========== 第3步：登录成功后，生成JWT令牌 ==========
        // 思考：JWT里应该放什么信息？
        // 原则：只放必要信息（用户ID），不放敏感信息（密码）
        Map<String, Object> claims = new HashMap<>();
        claims.put(JwtClaimsConstant.EMP_ID, employee.getId());  // 员工ID
        
        String token = JwtUtil.createJWT(
                jwtProperties.getAdminSecretKey(),  // 签名密钥（配置文件读取）
                jwtProperties.getAdminTtl(),        // 过期时间（毫秒）
                claims);                            // 自定义数据
        
        // 思考：为什么用JWT而不是Session？
        // 1. 无状态：服务端不存储，易于水平扩展
        // 2. 跨域友好：可以放在Header中传输
        // 3. 自包含：令牌本身携带用户信息

        // ========== 第4步：构造返回对象 ==========
        EmployeeLoginVO employeeLoginVO = EmployeeLoginVO.builder()
                .id(employee.getId())
                .userName(employee.getUsername())
                .name(employee.getName())
                .token(token)  // 【重点】令牌返回给前端，后续请求需携带
                .build();

        // ========== 第5步：返回统一响应格式 ==========
        return Result.success(employeeLoginVO);
        // 响应示例：
        // {
        //   "code": 1,
        //   "msg": "操作成功",
        //   "data": {
        //     "id": 1,
        //     "userName": "admin",
        //     "name": "管理员",
        //     "token": "eyJhbGciOiJIUzI1NiJ9..."
        //   }
        // }
    }

    /**
     * 员工退出登录
     * 
     * 思考：为什么退出登录这么简单？
     * 答案：JWT是无状态的，服务端不存储登录状态
     *      退出只需前端删除本地token即可
     *      
     * 进阶：如果要实现"强制下线"功能？
     * 方案：服务端维护token黑名单（Redis存储）
     */
    @PostMapping("/logout")
    public Result<String> logout() {
        return Result.success();
    }
}



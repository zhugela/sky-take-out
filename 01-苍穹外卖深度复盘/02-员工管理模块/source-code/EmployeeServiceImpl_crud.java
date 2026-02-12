/**
 * ============================================================
 * 文件: EmployeeServiceImpl.java (CRUD方法提取)
 * 模块: 员工管理业务逻辑
 * 路径: sky-server/src/main/java/com/sky/service/impl/
 * ============================================================
 * 
 * 【职责】
 * 1. 处理业务逻辑
 * 2. DTO与Entity转换
 * 3. 设置默认值和审计字段
 * 4. 调用Mapper操作数据库
 * 
 * 【依赖关系】
 * Controller → Service → Mapper → DB
 */
package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.PasswordConstant;
import com.sky.constant.StatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.EmployeeDTO;
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.entity.Employee;
import com.sky.mapper.EmployeeMapper;
import com.sky.result.PageResult;
import com.sky.service.EmployeeService;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class EmployeeServiceImpl implements EmployeeService {

    @Autowired
    private EmployeeMapper employeeMapper;
    
    @Autowired
    private PasswordEncoder passwordEncoder;  // BCrypt密码编码器

    // ==================== 新增员工 ====================
    
    /**
     * 新增员工
     * 
     * 【业务流程】
     * 1. DTO → Entity 属性拷贝
     * 2. 设置默认值（状态、密码）
     * 3. 设置审计字段（创建时间、创建人等）
     * 4. 插入数据库
     * 
     * 【异常情况】
     * - username重复：抛出DuplicateKeyException → GlobalExceptionHandler捕获 → 40902
     */
    public void save(EmployeeDTO employeeDTO) {
        Employee employee = new Employee();

        // ========== 第1步：DTO → Entity 属性拷贝 ==========
        // BeanUtils.copyProperties(源对象, 目标对象)
        // 只拷贝同名同类型的属性
        // 
        // DTO有的字段：id, username, name, phone, sex, idNumber
        // Entity有的字段：以上 + password, status, createTime, updateTime, createUser, updateUser
        // 
        // 拷贝后，Entity的 password, status 等字段还是null
        BeanUtils.copyProperties(employeeDTO, employee);

        // ========== 第2步：设置默认状态 ==========
        // StatusConstant.ENABLE = 1 (启用)
        // StatusConstant.DISABLE = 0 (禁用)
        employee.setStatus(StatusConstant.ENABLE);

        // ========== 第3步：设置默认密码 ==========
        // PasswordConstant.DEFAULT_PASSWORD = "123456"
        // 使用BCrypt加密，每次加密结果不同
        // 示例结果：$2a$10$N.7yVE6i8bMf/TDf6VZ8ROxxxxxx
        employee.setPassword(
                passwordEncoder.encode(PasswordConstant.DEFAULT_PASSWORD)
        );
        // 
        // 思考：为什么不允许用户自己设置初始密码？
        // 答案：简化流程 + 统一管理
        //       用户首次登录后可以修改密码

        // ========== 第4步：设置审计字段 ==========
        // 这些字段用于记录"谁在什么时候创建/修改了这条记录"
        employee.setCreateTime(LocalDateTime.now());
        employee.setUpdateTime(LocalDateTime.now());
        
        // BaseContext.getCurrentId() 从ThreadLocal获取当前登录用户ID
        // 这个值在JWT拦截器中设置
        employee.setCreateUser(BaseContext.getCurrentId());
        employee.setUpdateUser(BaseContext.getCurrentId());
        //
        // 思考：如果用AOP自动填充，这里的代码可以省略
        // 见：AutoFillAspect.java

        // ========== 第5步：插入数据库 ==========
        employeeMapper.insert(employee);
        // SQL: INSERT INTO employee (name, username, password, ...) VALUES (?, ?, ?, ...)
        //
        // 如果username重复（唯一索引约束），会抛出：
        // org.springframework.dao.DuplicateKeyException
        // 被GlobalExceptionHandler捕获，返回：
        // {"code": 40902, "msg": "'zhangsan' 已存在"}
    }

    // ==================== 分页查询 ====================
    
    /**
     * 员工分页查询
     * 
     * 【PageHelper工作原理】
     * 1. startPage() 将分页参数存入ThreadLocal
     * 2. 紧接着的第一条SELECT会被拦截
     * 3. MyBatis Interceptor 自动拼接 LIMIT 和 COUNT
     * 4. 查询完成后自动清理ThreadLocal
     * 
     * 【注意事项】
     * - startPage() 必须紧跟在查询语句之前
     * - 如果中间有其他SQL，可能分页到错误的语句
     */
    @Override
    public PageResult pageQuery(EmployeePageQueryDTO employeePageQueryDTO) {
        
        // ========== 第1步：开启分页 ==========
        // PageHelper是MyBatis分页插件
        // 参数：当前页码（从1开始），每页条数
        PageHelper.startPage(
                employeePageQueryDTO.getPage(),
                employeePageQueryDTO.getPageSize()
        );
        // 
        // 内部原理：
        // 将分页参数存入 ThreadLocal
        // Key: com.github.pagehelper.PageMethod.LOCAL_PAGE
        // Value: Page对象

        // ========== 第2步：执行查询 ==========
        // PageHelper会拦截这条SQL，自动进行两件事：
        // 1. 先执行 SELECT COUNT(*) FROM employee WHERE ... 获取总数
        // 2. 再执行 SELECT * FROM employee WHERE ... LIMIT offset,size 获取数据
        Page<Employee> page = employeeMapper.pageQuery(employeePageQueryDTO);
        //
        // 假设 page=2, pageSize=10
        // 生成的SQL: SELECT * FROM employee 
        //            WHERE name LIKE '%张%' 
        //            ORDER BY create_time DESC 
        //            LIMIT 10, 10  (跳过10条，取10条)

        // ========== 第3步：提取结果 ==========
        long total = page.getTotal();           // 总记录数（来自COUNT查询）
        List<Employee> records = page.getResult();  // 当前页数据

        // ========== 第4步：封装返回 ==========
        return new PageResult(total, records);
        // 
        // 返回格式：
        // {
        //   "total": 100,
        //   "records": [
        //     {"id": 1, "name": "张三", ...},
        //     {"id": 2, "name": "张四", ...}
        //   ]
        // }
    }

    // ==================== 启用/禁用员工 ====================
    
    /**
     * 启用/禁用员工账号
     * 
     * 【设计亮点】
     * 复用update方法，通过动态SQL实现部分字段更新
     * 只传id和status，其他字段为null，动态SQL会忽略
     */
    @Override
    public void startOrStop(Integer status, Long id) {
        // 使用Builder模式构建对象
        // 只设置需要更新的字段
        Employee employee = Employee.builder()
                .id(id)
                .status(status)
                .build();
        // 此时 employee 对象：
        // id = 传入值
        // status = 传入值
        // 其他字段 = null

        employeeMapper.update(employee);
        // 动态SQL会生成：
        // UPDATE employee SET status=? WHERE id=?
        // 其他null字段不会出现在SQL中
    }

    // ==================== 根据ID查询 ====================
    
    /**
     * 根据ID查询员工
     * 
     * 【使用场景】
     * 编辑员工时，先查询员工信息回显到表单
     */
    @Override
    public Employee getById(Long id) {
        return employeeMapper.selectById(id);
        // SQL: SELECT * FROM employee WHERE id = ?
        //
        // 思考：返回的Employee包含password字段，安全吗？
        // 实际项目应该：
        // 1. 查询后手动清除 employee.setPassword(null)
        // 2. 或返回EmployeeVO而非Employee
        // 3. 或在Entity的password字段加 @JsonIgnore
    }

    // ==================== 编辑员工 ====================
    
    /**
     * 编辑员工信息
     * 
     * 【与新增的区别】
     * - 不需要设置默认密码（保留原密码）
     * - 不需要设置createTime/createUser
     * - 需要设置updateTime/updateUser
     */
    @Override
    public void update(EmployeeDTO employeeDTO) {
        Employee employee = new Employee();
        
        // DTO → Entity
        BeanUtils.copyProperties(employeeDTO, employee);
        
        // 只更新修改相关的审计字段
        employee.setUpdateTime(LocalDateTime.now());
        employee.setUpdateUser(BaseContext.getCurrentId());
        
        employeeMapper.update(employee);
        // 动态SQL：只更新非null的字段
        // UPDATE employee 
        // SET name=?, username=?, phone=?, sex=?, id_number=?, update_time=?, update_user=?
        // WHERE id=?
    }
}

/**
 * ============================================================
 * 【扩展阅读】BeanUtils.copyProperties vs 手动setter
 * ============================================================
 * 
 * BeanUtils优点：
 * - 代码简洁，一行搞定
 * - 字段多时不容易遗漏
 * 
 * BeanUtils缺点：
 * - 性能较差（使用反射）
 * - 浅拷贝（嵌套对象是引用）
 * - 类型不匹配时静默失败
 * - null值会覆盖
 * 
 * 替代方案：
 * 1. 手动setter：代码多但清晰
 * 2. MapStruct：编译期生成代码，性能好
 * 3. ModelMapper：功能强大但配置复杂
 * 
 * 生产建议：
 * - 简单场景用BeanUtils
 * - 高性能要求用MapStruct
 */



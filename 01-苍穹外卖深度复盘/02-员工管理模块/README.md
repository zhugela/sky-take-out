# 👥 员工管理模块深度复盘

## 📋 模块概览

| 项目 | 说明 |
|------|------|
| **功能** | 员工新增、分页查询、状态修改、信息编辑 |
| **技术栈** | Spring Boot + MyBatis + PageHelper + AOP自动填充 |
| **核心文件** | EmployeeController、EmployeeServiceImpl、EmployeeMapper |
| **设计模式** | 分层架构、AOP切面、动态SQL、Builder模式 |

---

## 🔄 员工管理功能矩阵

| 功能 | 请求方式 | 路径 | 说明 |
|------|---------|------|------|
| 新增员工 | POST | `/admin/employee` | 创建新员工，设置默认密码 |
| 分页查询 | GET | `/admin/employee/page` | 支持按姓名模糊搜索 |
| 启用/禁用 | POST | `/admin/employee/status/{status}` | 切换员工账号状态 |
| 根据ID查询 | GET | `/admin/employee/{id}` | 回显员工信息 |
| 编辑员工 | PUT | `/admin/employee` | 更新员工信息 |

---

## 📊 数据流转图

```
┌─────────────────────────────────────────────────────────────────────┐
│                         员工管理数据流                               │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│   【新增员工】                                                       │
│   前端表单 → EmployeeDTO → @Valid校验 → Service → Entity → DB       │
│              ↓                          ↓                          │
│         参数校验失败(40000)      BeanUtils.copyProperties           │
│                                   ↓                                │
│                              设置默认值:                             │
│                              - status=1(启用)                       │
│                              - password=BCrypt("123456")           │
│                              - createTime/updateTime               │
│                              - createUser/updateUser               │
│                                   ↓                                │
│                              AOP自动填充公共字段                      │
│                                   ↓                                │
│                              INSERT INTO employee                   │
│                                   ↓                                │
│                         唯一约束冲突? → 40902(数据重复)               │
│                                                                     │
│   【分页查询】                                                       │
│   ?page=1&pageSize=10&name=张                                       │
│              ↓                                                     │
│   EmployeePageQueryDTO → PageHelper.startPage() → 动态SQL           │
│              ↓                                                     │
│   SELECT * FROM employee WHERE name LIKE '%张%'                     │
│   ORDER BY create_time DESC LIMIT 0,10                             │
│              ↓                                                     │
│   Page<Employee> → PageResult(total, records)                      │
│                                                                     │
│   【启用/禁用】                                                      │
│   POST /status/0?id=1                                              │
│              ↓                                                     │
│   Employee.builder().id(1).status(0).build()                       │
│              ↓                                                     │
│   UPDATE employee SET status=0 WHERE id=1                          │
│                                                                     │
└─────────────────────────────────────────────────────────────────────┘
```

---

## 🏗️ 核心代码分析

### 1️⃣ 新增员工 - Controller层

```java
@PostMapping
@ApiOperation("新增员工")
public Result save(@Valid @RequestBody EmployeeDTO employeeDTO) {
    // @Valid: 触发DTO中的校验注解
    // - @NotBlank: 用户名、姓名、手机号等不能为空
    // - @Pattern: 手机号、身份证号格式校验
    // - @Size: 用户名长度2-20位
    log.info("新增员工：{}", employeeDTO);
    employeeService.save(employeeDTO);
    return Result.success();
}
```

**🤔 思考题**：
1. 为什么用 DTO 而不是直接用 Entity 接收参数？
   > 答：DTO只包含前端需要传的字段，Entity包含数据库所有字段（如createTime、password），分离后更安全、更清晰。

---

### 2️⃣ 新增员工 - Service层

```java
public void save(EmployeeDTO employeeDTO) {
    Employee employee = new Employee();
    
    // 第1步：DTO → Entity 属性拷贝
    // 只拷贝同名同类型的属性
    BeanUtils.copyProperties(employeeDTO, employee);
    
    // 第2步：设置默认值
    employee.setStatus(StatusConstant.ENABLE);  // 默认启用
    employee.setPassword(
        passwordEncoder.encode(PasswordConstant.DEFAULT_PASSWORD)  // 123456
    );
    
    // 第3步：设置审计字段
    employee.setCreateTime(LocalDateTime.now());
    employee.setUpdateTime(LocalDateTime.now());
    employee.setCreateUser(BaseContext.getCurrentId());  // 从ThreadLocal获取
    employee.setUpdateUser(BaseContext.getCurrentId());
    
    // 第4步：插入数据库
    employeeMapper.insert(employee);
    // 如果username重复，会抛出DuplicateKeyException → 40902
}
```

**🔑 关键知识点**：

| 知识点 | 说明 |
|--------|------|
| **BeanUtils.copyProperties** | Spring提供的属性拷贝工具，浅拷贝 |
| **默认密码** | 使用BCrypt加密，不能明文存储 |
| **审计字段** | createTime/User、updateTime/User，记录操作痕迹 |
| **ThreadLocal** | 从BaseContext获取当前登录用户ID |

---

### 3️⃣ 分页查询 - Service层

```java
@Override
public PageResult pageQuery(EmployeePageQueryDTO employeePageQueryDTO) {
    // 第1步：开启分页
    // PageHelper是MyBatis分页插件，基于ThreadLocal实现
    // 必须紧跟在查询语句之前调用
    PageHelper.startPage(
        employeePageQueryDTO.getPage(),      // 当前页码
        employeePageQueryDTO.getPageSize()   // 每页条数
    );
    
    // 第2步：执行查询（PageHelper会自动拼接LIMIT）
    Page<Employee> page = employeeMapper.pageQuery(employeePageQueryDTO);
    // 实际SQL: SELECT * FROM employee WHERE name LIKE '%张%' 
    //          ORDER BY create_time DESC LIMIT 0,10
    
    // 第3步：封装结果
    long total = page.getTotal();        // 总记录数
    List<Employee> records = page.getResult();  // 当前页数据
    
    return new PageResult(total, records);
}
```

**📦 PageHelper工作原理**：
```
1. startPage() 将分页参数存入ThreadLocal
2. 执行查询时，PageHelper拦截SQL
3. 先执行 SELECT COUNT(*) 获取总数
4. 再拼接 LIMIT offset,size 获取数据
5. 查询完成后自动清理ThreadLocal
```

---

### 4️⃣ 分页查询 - Mapper层（动态SQL）

```xml
<select id="pageQuery" resultType="com.sky.entity.Employee">
    select * from employee
    <where>
        <!-- 动态条件：只有name不为空时才拼接 -->
        <if test="name != null and name != ''">
            and name like concat('%',#{name},'%')
        </if>
    </where>
    order by create_time desc
</select>
```

**🧠 动态SQL标签**：

| 标签 | 作用 | 示例 |
|------|------|------|
| `<where>` | 智能添加WHERE，去掉多余AND | 避免 `WHERE AND name=...` |
| `<if>` | 条件判断 | `test="name != null"` |
| `<set>` | 智能添加SET，去掉多余逗号 | 用于UPDATE |
| `<foreach>` | 遍历集合 | IN查询、批量插入 |

---

### 5️⃣ 启用/禁用员工

```java
// Controller
@PostMapping("/status/{status}")
public Result startOrstop(@PathVariable Integer status, Long id) {
    employeeService.startOrStop(status, id);
    return Result.success();
}

// Service
@Override
public void startOrStop(Integer status, Long id) {
    // 使用Builder模式构建只包含需要更新字段的对象
    Employee employee = Employee.builder()
            .id(id)
            .status(status)
            .build();
    
    employeeMapper.update(employee);  // 动态SQL只更新非null字段
}
```

**💡 设计亮点**：
- 复用 `update` 方法，通过动态SQL实现部分字段更新
- Builder模式让代码更简洁
- 无需为每种更新场景写单独的SQL

---

### 6️⃣ 更新员工 - 动态SQL

```xml
<update id="update" parameterType="com.sky.entity.Employee">
    update employee
    <set>
        <!-- 只更新非null的字段 -->
        <if test="name != null">name=#{name},</if>
        <if test="phone != null">phone=#{phone},</if>
        <if test="username != null">username=#{username},</if>
        <if test="password != null">password=#{password},</if>
        <if test="status != null">status=#{status},</if>
        <if test="updateTime != null">update_time=#{updateTime},</if>
        <if test="updateUser != null">update_user=#{updateUser},</if>
    </set>
    where id=#{id}
</update>
```

**🤔 思考题**：
1. 为什么不写死所有字段？
   > 答：灵活复用。启用/禁用只需更新status，编辑信息需更新多个字段，都能复用同一个方法。

2. `<set>` 标签有什么用？
   > 答：自动去掉末尾多余的逗号，避免SQL语法错误。

---

## ⭐ AOP自动填充公共字段

### 核心原理

```
┌─────────────────────────────────────────────────────────────┐
│                    AOP自动填充流程                           │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│   Mapper方法调用                                             │
│        ↓                                                    │
│   检查是否有 @AutoFill 注解                                  │
│        ↓                                                    │
│   有注解 → AOP切面拦截                                       │
│        ↓                                                    │
│   获取操作类型 (INSERT / UPDATE)                             │
│        ↓                                                    │
│   通过反射获取Entity的setter方法                              │
│        ↓                                                    │
│   INSERT: 设置 createTime, createUser, updateTime, updateUser│
│   UPDATE: 设置 updateTime, updateUser                        │
│        ↓                                                    │
│   继续执行原方法                                             │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

### 自定义注解

```java
@Target(ElementType.METHOD)        // 作用于方法
@Retention(RetentionPolicy.RUNTIME) // 运行时保留
public @interface AutoFill {
    OperationType value();  // INSERT 或 UPDATE
}
```

### 切面实现

```java
@Aspect
@Component
public class AutoFillAspect {
    
    // 切入点：mapper包下所有带@AutoFill注解的方法
    @Pointcut("execution(* com.sky.mapper.*.*(..)) && @annotation(com.sky.annotation.AutoFill)")
    public void autoFillPointCut(){}
    
    @Before("autoFillPointCut()")
    public void autoFill(JoinPoint joinPoint) {
        // 1. 获取操作类型
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        AutoFill autoFill = signature.getMethod().getAnnotation(AutoFill.class);
        OperationType operationType = autoFill.value();
        
        // 2. 获取实体对象（方法的第一个参数）
        Object entity = joinPoint.getArgs()[0];
        
        // 3. 准备数据
        LocalDateTime now = LocalDateTime.now();
        Long currentId = BaseContext.getCurrentId();
        
        // 4. 通过反射设置值
        if (operationType == OperationType.INSERT) {
            // 新增：设置4个字段
            Method setCreateTime = entity.getClass().getDeclaredMethod("setCreateTime", LocalDateTime.class);
            setCreateTime.invoke(entity, now);
            // ... setCreateUser, setUpdateTime, setUpdateUser
        } else {
            // 更新：设置2个字段
            Method setUpdateTime = entity.getClass().getDeclaredMethod("setUpdateTime", LocalDateTime.class);
            setUpdateTime.invoke(entity, now);
            // ... setUpdateUser
        }
    }
}
```

### 使用方式

```java
@Mapper
public interface EmployeeMapper {
    
    @Insert("INSERT INTO employee ...")
    @AutoFill(value = OperationType.INSERT)  // 自动填充4个字段
    void insert(Employee employee);
    
    @AutoFill(value = OperationType.UPDATE)  // 自动填充2个字段
    void update(Employee employee);
}
```

**🏆 设计优势**：
1. **代码复用**：所有实体的公共字段统一处理
2. **解耦**：业务代码不需要关心审计字段
3. **一致性**：避免遗漏设置某个字段
4. **可扩展**：新增字段只需修改切面

---

## 📊 参数校验汇总

### EmployeeDTO 校验规则

```java
@Data
public class EmployeeDTO implements Serializable {
    
    private Long id;  // 新增时不传，编辑时必传
    
    @NotBlank(message = "用户名不能为空")
    @Size(min = 2, max = 20, message = "用户名长度应在2-20位之间")
    private String username;
    
    @NotBlank(message = "姓名不能为空")
    private String name;
    
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;
    
    @NotBlank(message = "性别不能为空")
    private String sex;
    
    @NotBlank(message = "身份证号不能为空")
    @Pattern(regexp = "^\\d{17}[\\dXx]$", message = "身份证号格式不正确")
    private String idNumber;
}
```

### EmployeePageQueryDTO 校验规则

```java
@Data
public class EmployeePageQueryDTO implements Serializable {
    
    @NotNull(message = "page不能为空")
    @Min(value = 1, message = "page must be >= 1")
    private Integer page;
    
    @NotNull(message = "pageSize不能为空")
    @Min(value = 1, message = "pageSize must be between 1 and 100")
    @Max(value = 100, message = "pageSize must be between 1 and 100")
    private Integer pageSize;
    
    private String name;  // 可选，模糊搜索
}
```

---

## 🚨 错误码场景

| 场景 | 错误码 | 触发条件 |
|------|--------|---------|
| 参数校验失败 | 40000 | 用户名为空、手机号格式错误等 |
| 账号已存在 | 40901 | username唯一约束冲突 |
| 数据重复 | 40902 | 其他唯一约束冲突 |
| 系统异常 | 50000 | 未知异常 |

---

## 🎯 面试高频问题

### Q1: BeanUtils.copyProperties 有什么坑？

| 问题 | 说明 |
|------|------|
| 浅拷贝 | 嵌套对象是引用拷贝，修改会相互影响 |
| 类型不匹配 | 同名但类型不同的字段不会拷贝 |
| null覆盖 | 源对象的null会覆盖目标对象的值 |
| 性能 | 使用反射，大量调用时性能较差 |

**替代方案**：MapStruct（编译期生成代码，性能更好）

### Q2: PageHelper 原理？线程安全吗？

```
原理：
1. startPage() 将分页参数存入 ThreadLocal
2. MyBatis Interceptor 拦截查询，从ThreadLocal取参数
3. 先执行COUNT查询总数，再拼接LIMIT查询数据
4. 查询完成后清理ThreadLocal

线程安全：
- 使用ThreadLocal，每个线程独立，是线程安全的
- 注意：startPage() 必须紧跟查询语句，否则可能分页到错误的SQL
```

### Q3: 为什么用AOP实现公共字段填充？

```
1. 关注点分离：业务代码不需要关心审计字段
2. 代码复用：所有实体统一处理，避免重复代码
3. 一致性：不会遗漏设置某个字段
4. 可维护：修改逻辑只需改切面，不影响业务代码
5. 可扩展：新增字段只需修改切面
```

### Q4: 动态SQL的 `<where>` 和 `<set>` 标签作用？

```xml
<!-- <where> 的作用 -->
<!-- 自动添加WHERE关键字 -->
<!-- 自动去掉开头多余的AND/OR -->

<where>
    <if test="name != null">AND name = #{name}</if>
</where>
<!-- 结果：WHERE name = #{name}  (去掉了AND) -->


<!-- <set> 的作用 -->
<!-- 自动添加SET关键字 -->
<!-- 自动去掉末尾多余的逗号 -->

<set>
    <if test="name != null">name = #{name},</if>
</set>
<!-- 结果：SET name = #{name}  (去掉了逗号) -->
```

---

## 📁 相关文件索引

```
sky-server/
├── controller/admin/EmployeeController.java   # REST接口
├── service/
│   ├── EmployeeService.java                   # 接口
│   └── impl/EmployeeServiceImpl.java          # 实现
├── mapper/EmployeeMapper.java                 # Mapper接口
├── aspect/AutoFillAspect.java                 # AOP切面
├── annotation/AutoFill.java                   # 自定义注解
└── resources/mapper/EmployeeMapper.xml        # 动态SQL

sky-pojo/
├── dto/EmployeeDTO.java                       # 新增/编辑参数
├── dto/EmployeePageQueryDTO.java              # 分页查询参数
└── entity/Employee.java                       # 实体类

sky-common/
├── result/PageResult.java                     # 分页结果封装
├── constant/StatusConstant.java               # 状态常量
└── constant/PasswordConstant.java             # 密码常量
```

---

**更新日期**: 2026-01-29  
**版本**: v1.0



/**
 * ============================================================
 * 文件: AutoFillAspect.java
 * 模块: AOP自动填充公共字段
 * 路径: sky-server/src/main/java/com/sky/aspect/
 * ============================================================
 * 
 * 【问题背景】
 * 每个实体都有公共字段：createTime, updateTime, createUser, updateUser
 * 如果每个Service都手动设置，会有大量重复代码
 * 
 * 【解决方案】
 * 使用AOP在Mapper方法执行前自动填充这些字段
 * 
 * 【AOP核心概念】
 * - Aspect: 切面（本类）
 * - Pointcut: 切入点（哪些方法会被拦截）
 * - Advice: 通知（拦截后执行什么逻辑）
 * - JoinPoint: 连接点（被拦截的方法信息）
 */
package com.sky.aspect;

import com.sky.annotation.AutoFill;
import com.sky.constant.AutoFillConstant;
import com.sky.context.BaseContext;
import com.sky.enumeration.OperationType;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

@Aspect      // 声明这是一个切面类
@Component   // 注册为Spring Bean
@Slf4j
public class AutoFillAspect {

    // ==================== 第1步：定义切入点 ====================
    
    /**
     * 切入点表达式
     * 
     * execution(* com.sky.mapper.*.*(..))
     * ↓
     * 匹配 com.sky.mapper 包下所有类的所有方法
     * 
     * && @annotation(com.sky.annotation.AutoFill)
     * ↓
     * 并且方法上有 @AutoFill 注解
     * 
     * 【表达式解析】
     * execution(返回值 包名.类名.方法名(参数))
     * *  : 任意返回值
     * *  : 任意类名
     * *  : 任意方法名
     * .. : 任意参数
     */
    @Pointcut("execution(* com.sky.mapper.*.*(..)) && @annotation(com.sky.annotation.AutoFill)")
    public void autoFillPointCut() {
        // 切入点方法，方法体为空
        // 只是一个标识，供@Before等引用
    }

    // ==================== 第2步：前置通知 ====================
    
    /**
     * 前置通知：在目标方法执行前执行
     * 
     * @param joinPoint 连接点，包含被拦截方法的信息
     * 
     * 【执行时机】
     * employeeMapper.insert(employee) 调用时
     * → 先执行 autoFill() 填充字段
     * → 再执行 insert() 插入数据库
     */
    @Before("autoFillPointCut()")
    public void autoFill(JoinPoint joinPoint) {
        log.info("开始进行公共字段自动填充...");

        // ========== 获取操作类型 ==========
        // 从被拦截方法上获取 @AutoFill 注解
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        AutoFill autoFill = signature.getMethod().getAnnotation(AutoFill.class);
        OperationType operationType = autoFill.value();  // INSERT 或 UPDATE

        // ========== 获取实体对象 ==========
        // joinPoint.getArgs() 获取方法参数
        // 约定：实体对象是第一个参数
        Object[] args = joinPoint.getArgs();
        if (args == null || args.length == 0) {
            return;  // 没有参数，直接返回
        }
        Object entity = args[0];  // 获取实体对象

        // ========== 准备填充数据 ==========
        LocalDateTime now = LocalDateTime.now();
        Long currentId = BaseContext.getCurrentId();  // 从ThreadLocal获取当前用户ID

        // ========== 根据操作类型填充字段 ==========
        if (operationType == OperationType.INSERT) {
            // 新增操作：填充4个字段
            fillField(entity, "setCreateTime", LocalDateTime.class, now);
            fillField(entity, "setCreateUser", Long.class, currentId);
            fillField(entity, "setUpdateTime", LocalDateTime.class, now);
            fillField(entity, "setUpdateUser", Long.class, currentId);
            
        } else if (operationType == OperationType.UPDATE) {
            // 更新操作：填充2个字段
            fillField(entity, "setUpdateTime", LocalDateTime.class, now);
            fillField(entity, "setUpdateUser", Long.class, currentId);
        }
    }

    /**
     * 通过反射调用setter方法
     * 
     * @param entity     实体对象
     * @param methodName setter方法名
     * @param paramType  参数类型
     * @param value      要设置的值
     */
    private void fillField(Object entity, String methodName, Class<?> paramType, Object value) {
        try {
            // 获取setter方法
            Method method = entity.getClass().getDeclaredMethod(methodName, paramType);
            // 调用setter方法
            method.invoke(entity, value);
        } catch (Exception e) {
            log.error("自动填充字段失败: {}", methodName, e);
        }
    }
}

/**
 * ============================================================
 * 【配套注解】@AutoFill
 * ============================================================
 * 
 * @Target(ElementType.METHOD)         // 作用于方法
 * @Retention(RetentionPolicy.RUNTIME) // 运行时保留（反射可获取）
 * public @interface AutoFill {
 *     OperationType value();  // INSERT 或 UPDATE
 * }
 * 
 * ============================================================
 * 【使用示例】
 * ============================================================
 * 
 * @Mapper
 * public interface EmployeeMapper {
 *     
 *     @Insert("INSERT INTO employee ...")
 *     @AutoFill(value = OperationType.INSERT)  // 自动填充4个字段
 *     void insert(Employee employee);
 *     
 *     @AutoFill(value = OperationType.UPDATE)  // 自动填充2个字段
 *     void update(Employee employee);
 * }
 * 
 * ============================================================
 * 【执行流程图】
 * ============================================================
 * 
 *   Service调用: employeeMapper.insert(employee)
 *                          ↓
 *   AOP检查: insert方法有@AutoFill(INSERT)注解
 *                          ↓
 *   @Before执行: autoFill(joinPoint)
 *                          ↓
 *   填充字段: entity.setCreateTime(now)
 *            entity.setCreateUser(currentId)
 *            entity.setUpdateTime(now)
 *            entity.setUpdateUser(currentId)
 *                          ↓
 *   执行原方法: 真正的INSERT SQL
 * 
 * ============================================================
 * 【为什么用反射而不是强制转换？】
 * ============================================================
 * 
 * 方案1（当前实现）：反射
 * Method method = entity.getClass().getDeclaredMethod("setCreateTime", LocalDateTime.class);
 * method.invoke(entity, now);
 * 
 * 方案2：强制转换
 * if (entity instanceof Employee) {
 *     ((Employee) entity).setCreateTime(now);
 * } else if (entity instanceof Dish) {
 *     ((Dish) entity).setCreateTime(now);
 * }
 * // 每新增一个实体都要加else if，不利于扩展
 * 
 * 方案3：定义公共接口
 * public interface Auditable {
 *     void setCreateTime(LocalDateTime time);
 *     void setUpdateTime(LocalDateTime time);
 *     // ...
 * }
 * 
 * public class Employee implements Auditable { ... }
 * 
 * ((Auditable) entity).setCreateTime(now);
 * // 优点：类型安全
 * // 缺点：所有实体都要实现接口
 * 
 * 结论：反射虽然性能略差，但最通用
 */



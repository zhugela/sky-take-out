/**
 * ============================================================
 * 文件: EmployeeMapper.java + EmployeeMapper.xml
 * 模块: 员工数据访问层
 * 路径: sky-server/src/main/java/com/sky/mapper/
 *       sky-server/src/main/resources/mapper/
 * ============================================================
 * 
 * 【MyBatis两种SQL写法】
 * 1. 注解方式：简单SQL直接写在接口方法上
 * 2. XML方式：复杂SQL（动态SQL）写在XML文件中
 * 
 * 【命名规范】
 * - Mapper接口：XxxMapper.java
 * - XML文件：XxxMapper.xml
 * - XML的namespace必须对应接口全路径
 */
package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.annotation.AutoFill;
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.entity.Employee;
import com.sky.enumeration.OperationType;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper  // 标记为MyBatis的Mapper接口，Spring会自动创建代理实现类
public interface EmployeeMapper {

    // ==================== 注解方式：简单SQL ====================
    
    /**
     * 根据用户名查询员工
     * 
     * @Select: 直接写SQL
     * #{username}: 参数占位符，防SQL注入
     * 
     * 【$和#的区别】
     * #{}: 预编译，防SQL注入，推荐使用
     * ${}: 字符串替换，有SQL注入风险，仅用于动态表名/列名
     */
    @Select("select * from employee where username = #{username}")
    Employee getByUsername(String username);

    /**
     * 根据ID查询员工
     */
    @Select("select * from employee where id = #{id}")
    Employee selectById(Long id);

    /**
     * 插入员工数据
     * 
     * @Insert: 插入SQL
     * @AutoFill: 自定义注解，触发AOP自动填充公共字段
     * 
     * 【字段映射】
     * Java属性：idNumber (驼峰)
     * 数据库列：id_number (下划线)
     * MyBatis会自动转换（需配置mapUnderscoreToCamelCase=true）
     */
    @Insert("insert into employee " +
            "(name, username, password, phone, sex, id_number, create_time, update_time, create_user, update_user, status) " +
            "values " +
            "(#{name}, #{username}, #{password}, #{phone}, #{sex}, #{idNumber}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser}, #{status})")
    @AutoFill(value = OperationType.INSERT)
    void insert(Employee employee);

    // ==================== XML方式：复杂SQL ====================
    
    /**
     * 分页查询
     * 
     * 方法声明在接口中，SQL写在XML文件中
     * XML中的id必须与方法名一致
     * 
     * 返回类型Page<Employee>是PageHelper提供的
     * 实际上MyBatis返回的是List<Employee>
     * PageHelper拦截器会将其包装成Page对象
     */
    Page<Employee> pageQuery(EmployeePageQueryDTO employeePageQueryDTO);

    /**
     * 更新员工信息
     * 
     * 使用动态SQL，只更新非null的字段
     * 实现了启用/禁用、编辑信息等多种场景的复用
     */
    @AutoFill(value = OperationType.UPDATE)
    void update(Employee employee);
}

/**
 * ============================================================
 * 【XML文件】EmployeeMapper.xml
 * ============================================================
 * 
 * <?xml version="1.0" encoding="UTF-8" ?>
 * <!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
 *         "http://mybatis.org/dtd/mybatis-3-mapper.dtd" >
 * <mapper namespace="com.sky.mapper.EmployeeMapper">
 *     
 *     <!-- 分页查询 -->
 *     <select id="pageQuery" resultType="com.sky.entity.Employee">
 *         select * from employee
 *         <where>
 *             <if test="name != null and name != ''">
 *                 and name like concat('%',#{name},'%')
 *             </if>
 *         </where>
 *         order by create_time desc
 *     </select>
 *     
 *     <!-- 更新员工信息（动态SQL） -->
 *     <update id="update" parameterType="com.sky.entity.Employee">
 *         update employee
 *         <set>
 *             <if test="name != null">name=#{name},</if>
 *             <if test="phone != null">phone=#{phone},</if>
 *             <if test="username != null">username=#{username},</if>
 *             <if test="password != null">password=#{password},</if>
 *             <if test="status != null">status=#{status},</if>
 *             <if test="updateTime != null">update_time=#{updateTime},</if>
 *             <if test="updateUser != null">update_user=#{updateUser},</if>
 *         </set>
 *         where id=#{id}
 *     </update>
 *     
 * </mapper>
 * 
 * ============================================================
 * 【动态SQL标签详解】
 * ============================================================
 * 
 * 1. <where> 标签
 *    - 自动添加 WHERE 关键字
 *    - 自动去掉开头多余的 AND/OR
 *    
 *    示例：
 *    <where>
 *        <if test="name != null">AND name = #{name}</if>
 *    </where>
 *    生成：WHERE name = #{name}  (AND被自动去掉)
 *    
 *    如果所有条件都为false，不会生成WHERE
 * 
 * 2. <if> 标签
 *    - 条件判断，test属性使用OGNL表达式
 *    - 常见写法：
 *      test="name != null"                    字段不为null
 *      test="name != null and name != ''"    字符串非空
 *      test="list != null and list.size > 0" 集合非空
 * 
 * 3. <set> 标签
 *    - 用于UPDATE语句
 *    - 自动添加 SET 关键字
 *    - 自动去掉末尾多余的逗号
 *    
 *    示例：
 *    <set>
 *        <if test="name != null">name=#{name},</if>
 *    </set>
 *    生成：SET name=#{name}  (逗号被自动去掉)
 * 
 * 4. <foreach> 标签
 *    - 用于遍历集合，常见于IN查询、批量插入
 *    
 *    示例（IN查询）：
 *    <foreach collection="ids" item="id" open="(" separator="," close=")">
 *        #{id}
 *    </foreach>
 *    生成：(1, 2, 3, 4)
 *    
 *    示例（批量插入）：
 *    INSERT INTO employee (name, phone) VALUES
 *    <foreach collection="list" item="emp" separator=",">
 *        (#{emp.name}, #{emp.phone})
 *    </foreach>
 *    生成：INSERT INTO employee (name, phone) VALUES ('张三','13800138000'),('李四','13900139000')
 * 
 * 5. <choose> <when> <otherwise>
 *    - 类似Java的switch-case
 *    
 *    <choose>
 *        <when test="status == 1">status = 1</when>
 *        <when test="status == 0">status = 0</when>
 *        <otherwise>status = -1</otherwise>
 *    </choose>
 * 
 * ============================================================
 * 【模糊查询的几种写法】
 * ============================================================
 * 
 * 1. concat函数（推荐）
 *    name like concat('%', #{name}, '%')
 *    
 * 2. ${}（不推荐，有SQL注入风险）
 *    name like '%${name}%'
 *    
 * 3. bind标签
 *    <bind name="nameLike" value="'%' + name + '%'"/>
 *    name like #{nameLike}
 */



package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.ErrorCode;
import com.sky.constant.MessageConstant;
import com.sky.constant.PasswordConstant;
import com.sky.constant.StatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.EmployeeDTO;
import com.sky.dto.EmployeeLoginDTO;
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.entity.Employee;
import com.sky.entity.LoginLog;
import com.sky.exception.AccountLockedException;
import com.sky.exception.AccountNotFoundException;
import com.sky.exception.BaseException;
import com.sky.exception.PasswordErrorException;
import com.sky.mapper.EmployeeMapper;
import com.sky.mapper.LoginLogMapper;
import com.sky.result.PageResult;
import com.sky.service.EmployeeService;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class EmployeeServiceImpl implements EmployeeService {

    @Autowired
    private EmployeeMapper employeeMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    @Autowired
    private LoginLogMapper loginLogMapper;

    /** 登录失败次数上限 */
    private static final int MAX_LOGIN_FAIL_COUNT = 5;
    /** 登录锁定时间（分钟） */
    private static final int LOGIN_LOCK_MINUTES = 5;
    /** Redis Key前缀：登录失败次数 */
    private static final String LOGIN_FAIL_KEY_PREFIX = "login:fail:";

    /**
     * 员工登录（带登录日志和失败次数限制）
     *
     * @param employeeLoginDTO
     * @param clientIp 客户端IP地址
     * @return
     */
    public Employee login(EmployeeLoginDTO employeeLoginDTO, String clientIp) {
        String username = employeeLoginDTO.getUsername();
        String password = employeeLoginDTO.getPassword();

        // 构建登录日志
        LoginLog loginLog = LoginLog.builder()
                .username(username)
                .loginIp(clientIp)
                .loginTime(LocalDateTime.now())
                .build();

        try {
            Employee employee = doLogin(username, password);

            // 登录成功：记录日志，清除失败次数
            loginLog.setStatus(1);
            loginLogMapper.insert(loginLog);
            redisTemplate.delete(LOGIN_FAIL_KEY_PREFIX + username);
            return employee;

        } catch (Exception e) {
            // 登录失败：记录日志
            loginLog.setStatus(0);
            loginLog.setFailReason(e.getMessage());
            loginLogMapper.insert(loginLog);

            // 如果是密码错误，记录失败次数
            if (e instanceof PasswordErrorException) {
                recordLoginFail(username);
            }

            throw e;
        }
    }

    /**
     * 执行登录核心逻辑
     */
    private Employee doLogin(String username, String password) {
        String failKey = LOGIN_FAIL_KEY_PREFIX + username;

        // 1、检查是否已被锁定（登录失败次数过多）
        Integer failCount = (Integer) redisTemplate.opsForValue().get(failKey);
        if (failCount != null && failCount >= MAX_LOGIN_FAIL_COUNT) {
            throw new BaseException(ErrorCode.LOGIN_LIMIT_ERROR,
                    "登录失败次数过多，请" + LOGIN_LOCK_MINUTES + "分钟后再试");
        }

        // 2、根据用户名查询数据库中的数据
        Employee employee = employeeMapper.getByUsername(username);

        // 3、处理各种异常情况（用户名不存在、密码不对、账号被锁定）
        if (employee == null) {
            //账号不存在
            throw new AccountNotFoundException(MessageConstant.ACCOUNT_NOT_FOUND);
        }

        // 4、密码校验（使用 BCrypt 比对）
        if (!passwordEncoder.matches(password, employee.getPassword())) {
            //密码错误
            throw new PasswordErrorException(MessageConstant.PASSWORD_ERROR);
        }

        // 5、检查账号状态
        if (employee.getStatus() == StatusConstant.DISABLE) {
            //账号被锁定
            throw new AccountLockedException(MessageConstant.ACCOUNT_LOCKED);
        }

        // 6、登录成功，返回实体对象
        return employee;
    }

    /**
     * 记录登录失败次数（Redis自增 + 设置过期时间）
     */
    private void recordLoginFail(String username) {
        String failKey = LOGIN_FAIL_KEY_PREFIX + username;
        redisTemplate.opsForValue().increment(failKey);
        redisTemplate.expire(failKey, LOGIN_LOCK_MINUTES, TimeUnit.MINUTES);
    }

    /**
     * 新增员工
     *
     * @param employeeDTO
     */
    public void save(EmployeeDTO employeeDTO) {
        Employee employee = new Employee();

        //对象属性拷贝
        BeanUtils.copyProperties(employeeDTO, employee);

        //设置账号的状态，默认正常状态 1表示正常 0表示锁定
        employee.setStatus(StatusConstant.ENABLE);

        //设置密码，默认密码123456
        // 2. 再设置默认密码（BCrypt）
        employee.setPassword(
                passwordEncoder.encode(PasswordConstant.DEFAULT_PASSWORD)
        );


        //设置当前记录的创建时间和修改时间
        employee.setCreateTime(LocalDateTime.now());
        employee.setUpdateTime(LocalDateTime.now());

        //设置当前记录创建人id和修改人id
        employee.setCreateUser(BaseContext.getCurrentId());//目前写个假数据，后期修改
        employee.setUpdateUser(BaseContext.getCurrentId());

        employeeMapper.insert(employee);//后续步骤定义
    }
    /*
    *分页查询
    *
    *
    */
    @Override
    public PageResult pageQuery(EmployeePageQueryDTO employeePageQueryDTO) {
        //开始分页查询
        PageHelper.startPage(employeePageQueryDTO.getPage(),employeePageQueryDTO.getPageSize());
        Page<Employee> page =employeeMapper.pageQuery(employeePageQueryDTO);

        long total = page.getTotal();
        List<Employee> records = page.getResult();

        return new PageResult(total,records);
    }
    /*
    * 启用/禁用员工账号
    * */
    @Override
    public void startOrStop(Integer status, Long id) {
        Employee employee = Employee.builder()
                .id(id)
                .status(status)
                .build();
        employeeMapper.update(employee);
    }
    /**
     * 根据id查询员工
     * @param id
     * @return
     */
    @Override
    public Employee getById(Long id) {
        return employeeMapper.selectById(id);
    }
    /**
     * 编辑员工信息
     * @param employeeDTO
     */
    @Override
    public void update(EmployeeDTO employeeDTO) {
        Employee  employee = new Employee();
        BeanUtils.copyProperties(employeeDTO, employee);
        employee.setUpdateTime(LocalDateTime.now());
        employee.setUpdateUser(BaseContext.getCurrentId());
        employeeMapper.update(employee);
    }
}

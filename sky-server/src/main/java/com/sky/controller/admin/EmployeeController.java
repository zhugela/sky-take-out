package com.sky.controller.admin;

import com.sky.constant.JwtClaimsConstant;
import com.sky.dto.EmployeeDTO;
import com.sky.dto.EmployeeLoginDTO;
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.entity.Employee;
import com.sky.properties.JwtProperties;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.EmployeeService;
import com.sky.utils.JwtUtil;
import com.sky.vo.EmployeeLoginVO;
import io.jsonwebtoken.Claims;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 员工管理
 */
@RestController
@RequestMapping("/admin/employee")
@Slf4j
@Validated
public class EmployeeController {

    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private JwtProperties jwtProperties;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    /** Redis Key前缀：Token黑名单 */
    private static final String TOKEN_BLACKLIST_PREFIX = "token:blacklist:";

    /**
     * 登录
     *
     * @param employeeLoginDTO
     * @param request
     * @return
     */
    @PostMapping("/login")
    public Result<EmployeeLoginVO> login(@Valid @RequestBody EmployeeLoginDTO employeeLoginDTO,
                                         HttpServletRequest request) {
        log.info("员工登录：{}", employeeLoginDTO);

        // 获取客户端IP
        String clientIp = getClientIp(request);
        Employee employee = employeeService.login(employeeLoginDTO, clientIp);

        //登录成功后，生成jwt令牌
        Map<String, Object> claims = new HashMap<>();
        claims.put(JwtClaimsConstant.EMP_ID, employee.getId());
        String token = JwtUtil.createJWT(
                jwtProperties.getAdminSecretKey(),
                jwtProperties.getAdminTtl(),
                claims);

        EmployeeLoginVO employeeLoginVO = EmployeeLoginVO.builder()
                .id(employee.getId())
                .userName(employee.getUsername())
                .name(employee.getName())
                .token(token)
                .build();

        return Result.success(employeeLoginVO);
    }

    /**
     * 退出（将Token加入黑名单）
     *
     * @param request
     * @return
     */
    @PostMapping("/logout")
    public Result<String> logout(HttpServletRequest request) {
        String token = request.getHeader(jwtProperties.getAdminTokenName());
        if (token != null && !token.isEmpty()) {
            try {
                // 解析Token获取过期时间
                Claims claims = JwtUtil.parseJWT(jwtProperties.getAdminSecretKey(), token);
                long expireTime = claims.getExpiration().getTime() - System.currentTimeMillis();
                if (expireTime > 0) {
                    // 将Token加入黑名单，过期时间与Token剩余有效期一致
                    redisTemplate.opsForValue().set(
                            TOKEN_BLACKLIST_PREFIX + token, "1",
                            expireTime, TimeUnit.MILLISECONDS);
                    log.info("Token已加入黑名单，剩余有效期：{}ms", expireTime);
                }
            } catch (Exception e) {
                // Token已过期或无效，无需加入黑名单
                log.info("Token已过期或无效，无需加入黑名单");
            }
        }
        return Result.success();
    }

    /**
     * 获取客户端真实IP地址
     */
    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        // 多代理情况下取第一个IP
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }

    /*
     * 新增员工
     */
    @PostMapping
    @ApiOperation("新增员工")
    public Result save(@Valid @RequestBody EmployeeDTO employeeDTO) {
        log.info("新增员工：{}", employeeDTO);
        employeeService.save(employeeDTO);//该方法后续步骤会定义
        return Result.success();
    }
    /*
     * 员工分页查询
     * */

    @GetMapping("/page")
    @ApiOperation("员工分页查询")
    public Result<PageResult> page(@Valid @ModelAttribute EmployeePageQueryDTO employeePageQueryDTO) {
        log.info("员工分页查询，参数为：{}", employeePageQueryDTO);
        PageResult pageResult = employeeService.pageQuery(employeePageQueryDTO);
        return Result.success(pageResult);
    }

    /*
     * 启用/禁用员工账号
     * */
    @PostMapping("/status/{status}")
    @ApiOperation("启用禁用员工账号")
    public Result startOrstop(@PathVariable Integer status, Long id) {
        log.info("启用禁用员工账号，参数为：{}，{}", status, id);
        employeeService.startOrStop(status, id);
        return Result.success();
    }

    /*
     * 根据id查询员工*/
    @GetMapping("/{id}")
    @ApiOperation("根据id查询员工")
    public Result<Employee> getById(@PathVariable Long id) {
        log.info("根据id查询员工，参数为：{}", id);
        Employee employee = employeeService.getById(id);
        return Result.success(employee);
    }
    /*
    * 编辑员工信息
    * */
    @PutMapping
    @ApiOperation("编辑员工信息")
    public Result update(@RequestBody EmployeeDTO employeeDTO) {
        log.info("编辑员工信息，参数为：{}", employeeDTO);
        employeeService.update(employeeDTO);
        return Result.success();
    }
}
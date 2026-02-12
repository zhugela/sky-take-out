package com.sky.handler;

import com.sky.constant.ErrorCode;
import com.sky.exception.*;
import com.sky.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 全局异常处理器
 * 
 * 统一捕获各类异常，返回规范的错误码和错误信息
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // ==================== 业务异常处理 ====================

    /**
     * 捕获自定义业务异常（带错误码）
     */
    @ExceptionHandler(BaseException.class)
    public Result<Void> handleBaseException(BaseException ex) {
        log.error("业务异常：code={}, msg={}", ex.getCode(), ex.getMessage());
        return Result.error(ex.getCode(), ex.getMessage());
    }

    /**
     * 账号不存在异常
     */
    @ExceptionHandler(AccountNotFoundException.class)
    public Result<Void> handleAccountNotFoundException(AccountNotFoundException ex) {
        log.error("账号不存在：{}", ex.getMessage());
        return Result.error(ErrorCode.ACCOUNT_NOT_FOUND_ERROR, ex.getMessage());
    }

    /**
     * 账号锁定异常
     */
    @ExceptionHandler(AccountLockedException.class)
    public Result<Void> handleAccountLockedException(AccountLockedException ex) {
        log.error("账号被锁定：{}", ex.getMessage());
        return Result.error(ErrorCode.ACCOUNT_LOCKED_ERROR, ex.getMessage());
    }

    /**
     * 密码错误异常
     */
    @ExceptionHandler(PasswordErrorException.class)
    public Result<Void> handlePasswordErrorException(PasswordErrorException ex) {
        log.error("密码错误：{}", ex.getMessage());
        return Result.error(ErrorCode.PASSWORD_ERROR, ex.getMessage());
    }

    /**
     * 登录失败异常
     */
    @ExceptionHandler(LoginFailedException.class)
    public Result<Void> handleLoginFailedException(LoginFailedException ex) {
        log.error("登录失败：{}", ex.getMessage());
        return Result.error(ErrorCode.LOGIN_FAILED_ERROR, ex.getMessage());
    }

    /**
     * 用户未登录异常
     */
    @ExceptionHandler(UserNotLoginException.class)
    public Result<Void> handleUserNotLoginException(UserNotLoginException ex) {
        log.error("用户未登录：{}", ex.getMessage());
        return Result.error(ErrorCode.NOT_LOGIN_ERROR, ex.getMessage());
    }

    /**
     * 删除不允许异常
     */
    @ExceptionHandler(DeletionNotAllowedException.class)
    public Result<Void> handleDeletionNotAllowedException(DeletionNotAllowedException ex) {
        log.error("删除不允许：{}", ex.getMessage());
        return Result.error(ErrorCode.DELETE_NOT_ALLOWED_ERROR, ex.getMessage());
    }

    // ==================== 参数校验异常 ====================

    /**
     * 处理 @Valid 校验失败异常（RequestBody）
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleMethodArgumentNotValidException(MethodArgumentNotValidException ex) {
        List<FieldError> fieldErrors = ex.getBindingResult().getFieldErrors();
        String errorMsg = fieldErrors.stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.error("参数校验失败：{}", errorMsg);
        return Result.error(ErrorCode.PARAMS_ERROR, errorMsg);
    }

    /**
     * 处理 @Valid 校验失败异常（表单）
     */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBindException(BindException ex) {
        List<FieldError> fieldErrors = ex.getBindingResult().getFieldErrors();
        String errorMsg = fieldErrors.stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.error("表单参数校验失败：{}", errorMsg);
        return Result.error(ErrorCode.PARAMS_ERROR, errorMsg);
    }

    /**
     * 处理 @Validated 校验失败异常（PathVariable/RequestParam）
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraintViolationException(ConstraintViolationException ex) {
        Set<ConstraintViolation<?>> violations = ex.getConstraintViolations();
        String errorMsg = violations.stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.joining("; "));
        log.error("约束校验失败：{}", errorMsg);
        return Result.error(ErrorCode.PARAMS_ERROR, errorMsg);
    }

    /**
     * 缺少请求参数
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingServletRequestParameterException(MissingServletRequestParameterException ex) {
        String errorMsg = "缺少必填参数: " + ex.getParameterName();
        log.error("缺少参数：{}", errorMsg);
        return Result.error(ErrorCode.PARAMS_NULL_ERROR, errorMsg);
    }

    /**
     * 参数类型不匹配
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException ex) {
        String errorMsg = "参数类型错误: " + ex.getName() + " 应为 " + ex.getRequiredType().getSimpleName();
        log.error("参数类型错误：{}", errorMsg);
        return Result.error(ErrorCode.PARAMS_FORMAT_ERROR, errorMsg);
    }

    // ==================== 数据库异常 ====================

    /**
     * 处理SQL唯一约束冲突（账号重复等）
     */
    @ExceptionHandler(SQLIntegrityConstraintViolationException.class)
    public Result<Void> handleSQLIntegrityConstraintViolationException(SQLIntegrityConstraintViolationException ex) {
        String message = ex.getMessage();
        log.error("数据库约束异常：{}", message);
        
        // Duplicate entry 'zhangsan' for key 'employee.idx_username'
        if (message.contains("Duplicate entry")) {
            String[] split = message.split(" ");
            String duplicateValue = split[2];
            return Result.error(ErrorCode.DATA_DUPLICATE_ERROR, duplicateValue + " 已存在");
        }
        
        return Result.error(ErrorCode.DATABASE_ERROR, "数据操作异常");
    }

    /**
     * 处理Spring包装的重复键异常（这是最常见的情况）
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicateKeyException(DuplicateKeyException ex) {
        String message = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
        log.error("重复键异常：{}", message);
        
        // Duplicate entry 'zhangsan' for key 'employee.idx_username'
        if (message != null && message.contains("Duplicate entry")) {
            // 提取重复的值，如 'zhangsan'
            int start = message.indexOf("'") + 1;
            int end = message.indexOf("'", start);
            if (start > 0 && end > start) {
                String duplicateValue = message.substring(start, end);
                return Result.error(ErrorCode.DATA_DUPLICATE_ERROR, "'" + duplicateValue + "' 已存在");
            }
        }
        
        return Result.error(ErrorCode.DATA_DUPLICATE_ERROR, "数据已存在");
    }

    // ==================== 文件上传异常 ====================

    /**
     * 【改进点2】上传文件过大异常
     * 当文件超过 spring.servlet.multipart.max-file-size 时触发
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex) {
        log.error("上传文件过大：{}", ex.getMessage());
        return Result.error(ErrorCode.UPLOAD_FAILED_ERROR, "上传文件过大，最大支持5MB");
    }

    // ==================== HTTP请求异常 ====================

    /**
     * 请求方法不支持
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleHttpRequestMethodNotSupportedException(HttpRequestMethodNotSupportedException ex) {
        log.error("请求方法不支持：{}", ex.getMessage());
        return Result.error(ErrorCode.PARAMS_ERROR, "不支持 " + ex.getMethod() + " 请求");
    }

    /**
     * 404 接口不存在
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public Result<Void> handleNoHandlerFoundException(NoHandlerFoundException ex) {
        log.error("接口不存在：{}", ex.getRequestURL());
        return Result.error(ErrorCode.NOT_FOUND_ERROR, "接口不存在: " + ex.getRequestURL());
    }

    // ==================== 兜底异常 ====================

    /**
     * 未知运行时异常
     */
    @ExceptionHandler(RuntimeException.class)
    public Result<Void> handleRuntimeException(RuntimeException ex) {
        log.error("运行时异常", ex);
        return Result.error(ErrorCode.SYSTEM_ERROR, "系统繁忙，请稍后重试");
    }

    /**
     * 所有未捕获的异常
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception ex) {
        log.error("系统异常", ex);
        return Result.error(ErrorCode.SYSTEM_ERROR, "系统异常，请联系管理员");
    }
}

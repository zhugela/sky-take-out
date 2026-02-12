package com.sky.controller.admin;

import com.sky.constant.MessageConstant;
import com.sky.result.Result;
import com.sky.utils.AliOssUtil;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.UUID;

/**
 * 通用接口 —— 文件上传
 *
 * 【职责】
 * 接收前端上传的文件，生成唯一文件名，委托AliOssUtil上传到阿里云OSS，返回文件公网URL
 *
 * 【使用场景】
 * 菜品管理 → 上传菜品图片
 * 套餐管理 → 上传套餐图片
 *
 * 【接口设计】
 * POST /admin/common/upload
 * - 参数：MultipartFile file（表单文件）
 * - 返回：Result<String>（文件的公网访问URL）
 */
@RestController
@RequestMapping("/admin/common")
@Api(tags = "通用接口")
@Slf4j
public class CommonController {

    // 【注入说明】
    // AliOssUtil 是在 OssConfiguration 中通过 @Bean 创建的
    // Spring 自动注入，Controller 不需要关心 OSS 的配置细节
    @Autowired
    private AliOssUtil aliOssUtil;

    /**
     * 文件上传接口
     *
     * 【完整流程】
     * 1. 前端通过 form-data 上传文件，字段名为 "file"
     * 2. Spring MVC 自动将请求体解析为 MultipartFile 对象
     * 3. 提取原始文件名的扩展名（保留文件类型信息）
     * 4. UUID 生成唯一文件名（防止同名文件覆盖）
     * 5. 调用 AliOssUtil 上传到 OSS
     * 6. 返回文件的公网 URL
     *
     * 【参数说明】
     * @param file - Spring MVC 自动解析的文件对象
     *             - 参数名 "file" 必须与前端 form-data 的字段名一致
     *             - 包含文件内容、原始文件名、文件类型等信息
     *
     * 【返回值】
     * 成功：Result.success(文件URL)
     * 失败：Result.error("文件上传失败")
     */
    @PostMapping("/upload")
    @ApiOperation("文件上传")
    public Result<String> upload(MultipartFile file){
        log.info("文件上传：{}", file);

        try {
            // ========== Step 1: 获取原始文件名 ==========
            // 例: "红烧肉.png"、"宫保鸡丁.jpg"
            String originalFilename = file.getOriginalFilename();

            // ========== Step 2: 提取扩展名 ==========
            // lastIndexOf(".") 找到最后一个点的位置
            // substring 从该位置截取到末尾，得到 ".png"、".jpg"
            // 注意：如果文件名无扩展名，这里会出问题（改进点之一）
            String extension = originalFilename.substring(originalFilename.lastIndexOf("."));

            // ========== Step 3: UUID生成唯一文件名 ==========
            // UUID.randomUUID() 生成 32 位随机字符串，如 "550e8400-e29b-41d4-a716-446655440000"
            // 拼接扩展名后："550e8400-e29b-41d4-a716-446655440000.png"
            // 【为什么用UUID而不用时间戳】
            // - 时间戳在并发情况下可能重复（毫秒级精度不够）
            // - UUID 基于随机数，重复概率极低（约 2^122 分之一）
            String objectName = UUID.randomUUID().toString() + extension;

            // ========== Step 4: 上传到OSS并获取URL ==========
            // file.getBytes() 将 MultipartFile 转为字节数组
            // aliOssUtil.upload() 执行实际上传，返回公网URL
            // 返回值格式：https://sky-take-out1220.oss-cn-beijing.aliyuncs.com/UUID.png
            String filePath = aliOssUtil.upload(file.getBytes(), objectName);
            return Result.success(filePath);

        } catch (IOException e) {
            // 【异常说明】
            // file.getBytes() 可能抛出 IOException（文件读取失败）
            // 捕获后记录日志，返回通用错误信息
            // 【问题】：异常被吞掉了，OSS上传失败时也不会抛出到这里（改进点之一）
            log.error("文件上传失败：{}", e);
        }

        // 执行到这里说明上传失败
        // MessageConstant.UPLOAD_FAILED = "文件上传失败"
        return Result.error(MessageConstant.UPLOAD_FAILED);
    }
}

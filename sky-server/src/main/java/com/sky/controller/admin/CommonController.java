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
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * 通用接口
 */
@RestController
@RequestMapping("/admin/common")
@Api(tags = "通用接口")
@Slf4j
public class CommonController {

    /**
     * 【改进点1】允许上传的图片格式白名单
     */
    private static final List<String> ALLOWED_EXTENSIONS = Arrays.asList(
            ".jpg", ".jpeg", ".png", ".gif", ".bmp", ".webp"
    );

    /**
     * 【改进点2】文件大小上限：5MB（代码层校验，配合application.yml配置层限制）
     */
    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;

    @Autowired
    private AliOssUtil aliOssUtil;

    /**
     * 文件上传
     * @param file 前端上传的文件
     * @return 文件公网URL
     */
    @PostMapping("/upload")
    @ApiOperation("文件上传")
    public Result<String> upload(MultipartFile file) {
        log.info("文件上传：{}", file.getOriginalFilename());

        // 【改进点4】空文件名防御
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isEmpty()) {
            return Result.error("文件名不能为空");
        }

        // 【改进点4】扩展名安全提取
        int dotIndex = originalFilename.lastIndexOf(".");
        if (dotIndex <= 0) {
            return Result.error("文件名无效，缺少扩展名");
        }
        String extension = originalFilename.substring(dotIndex).toLowerCase();

        // 【改进点1】文件类型白名单校验
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return Result.error("只支持上传图片文件（jpg/jpeg/png/gif/bmp/webp）");
        }

        // 【改进点2】文件大小校验
        if (file.getSize() > MAX_FILE_SIZE) {
            return Result.error("文件大小不能超过5MB");
        }

        try {
            // UUID生成唯一文件名
            String objectName = UUID.randomUUID().toString() + extension;
            // 上传到OSS并获取URL
            String filePath = aliOssUtil.upload(file.getBytes(), objectName);
            return Result.success(filePath);
        } catch (IOException e) {
            log.error("文件读取失败：{}", e.getMessage());
        } catch (RuntimeException e) {
            // 【改进点3】捕获AliOssUtil抛出的OSS异常
            log.error("OSS上传失败：{}", e.getMessage());
        }

        return Result.error(MessageConstant.UPLOAD_FAILED);
    }
}
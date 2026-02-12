package com.sky.utils;

/**
 * 阿里云 OSS 文件上传工具类
 *
 * 改进点：
 * 1. 异常处理优化：System.out → log，异常向上抛出而非吞掉
 * 2. OSSClient连接复用：构造时创建一次，多次复用，应用关闭时销毁
 * 3. 新增delete方法：支持删除OSS上的旧文件
 */
import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.OSSException;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import javax.annotation.PreDestroy;
import java.io.ByteArrayInputStream;

@Data
@Slf4j
public class AliOssUtil {

    private String endpoint;
    private String accessKeyId;
    private String accessKeySecret;
    private String bucketName;
    private OSS ossClient;  // 【改进点5】复用OSSClient，避免每次创建销毁

    /**
     * 构造函数：初始化配置参数并创建OSSClient
     * 【改进点5】OSSClient在Bean初始化时创建一次，多次复用
     */
    public AliOssUtil(String endpoint, String accessKeyId, String accessKeySecret, String bucketName) {
        this.endpoint = endpoint;
        this.accessKeyId = accessKeyId;
        this.accessKeySecret = accessKeySecret;
        this.bucketName = bucketName;
        this.ossClient = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);
        log.info("OSSClient初始化完成, endpoint={}, bucket={}", endpoint, bucketName);
    }

    /**
     * 文件上传
     *
     * @param bytes      文件字节数组
     * @param objectName OSS中的文件名
     * @return 文件公网访问URL
     */
    public String upload(byte[] bytes, String objectName) {
        try {
            // 创建PutObject请求
            ossClient.putObject(bucketName, objectName, new ByteArrayInputStream(bytes));
        } catch (OSSException oe) {
            // 【改进点3】使用log替代System.out，并向上抛出异常
            log.error("OSS服务端异常 - ErrorCode: {}, ErrorMessage: {}, RequestId: {}, HostId: {}",
                    oe.getErrorCode(), oe.getErrorMessage(), oe.getRequestId(), oe.getHostId());
            throw new RuntimeException("OSS上传失败: " + oe.getErrorMessage(), oe);
        } catch (ClientException ce) {
            // 【改进点3】客户端异常（网络不通等）也向上抛出
            log.error("OSS客户端异常 - ErrorMessage: {}", ce.getMessage());
            throw new RuntimeException("OSS客户端异常: " + ce.getMessage(), ce);
        }

        // 文件访问路径规则 https://BucketName.Endpoint/ObjectName
        String url = "https://" + bucketName + "." + endpoint + "/" + objectName;
        log.info("文件上传成功: {}", url);
        return url;
    }

    /**
     * 【改进点6】删除OSS上的文件
     *
     * @param objectName OSS中的文件名（不含URL前缀）
     */
    public void delete(String objectName) {
        try {
            ossClient.deleteObject(bucketName, objectName);
            log.info("OSS文件删除成功: {}", objectName);
        } catch (OSSException oe) {
            log.error("OSS文件删除失败 - ErrorCode: {}, ErrorMessage: {}", oe.getErrorCode(), oe.getErrorMessage());
        } catch (ClientException ce) {
            log.error("OSS文件删除失败(客户端异常) - ErrorMessage: {}", ce.getMessage());
        }
    }

    /**
     * 从完整URL中提取objectName
     * 例: "https://sky-take-out1220.oss-cn-beijing.aliyuncs.com/uuid.png" → "uuid.png"
     *
     * @param url 文件的完整URL
     * @return objectName，提取失败返回null
     */
    public String extractObjectName(String url) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        String prefix = "https://" + bucketName + "." + endpoint + "/";
        if (url.startsWith(prefix)) {
            return url.substring(prefix.length());
        }
        return null;
    }

    /**
     * 【改进点5】应用关闭时释放OSSClient资源
     */
    @PreDestroy
    public void destroy() {
        if (ossClient != null) {
            ossClient.shutdown();
            log.info("OSSClient已关闭");
        }
    }
}

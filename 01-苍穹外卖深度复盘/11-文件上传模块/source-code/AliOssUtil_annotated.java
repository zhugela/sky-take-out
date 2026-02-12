package com.sky.utils;

import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.OSSException;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import java.io.ByteArrayInputStream;

/**
 * 阿里云 OSS 文件上传工具类
 *
 * 【职责】
 * 封装阿里云 OSS SDK 的文件上传操作，对外提供简单的 upload(bytes, objectName) 方法
 *
 * 【设计模式】
 * 工具类模式 —— 封装第三方SDK，隔离变化
 * 如果将来换成腾讯云COS或AWS S3，只需修改这个类或新建实现类
 *
 * 【Bean创建方式】
 * 不是通过 @Component 扫描创建的
 * 而是在 OssConfiguration 中通过 @Bean 方法手动创建
 * 原因：需要注入配置参数（endpoint、accessKeyId等）
 *
 * 【为什么用 @Data + @AllArgsConstructor 而不是 @Component】
 * 因为4个字段不是从配置文件直接注入的
 * 而是通过 OssConfiguration 的 @Bean 方法传参构造的
 * @AllArgsConstructor 生成全参构造器，方便 new AliOssUtil(endpoint, keyId, keySecret, bucket)
 */
@Data
@AllArgsConstructor
@Slf4j
public class AliOssUtil {

    // ========== 4个核心配置参数 ==========
    // 这些值来自 application.yml → AliOssProperties → OssConfiguration 注入

    private String endpoint;        // OSS访问域名，如 "oss-cn-beijing.aliyuncs.com"
    private String accessKeyId;     // 阿里云 AccessKey ID（身份标识）
    private String accessKeySecret; // 阿里云 AccessKey Secret（签名密钥）
    private String bucketName;      // 存储桶名称，如 "sky-take-out1220"

    /**
     * 文件上传到阿里云 OSS
     *
     * 【核心流程】
     * 1. 创建 OSSClient（SDK客户端）
     * 2. 调用 putObject 上传文件
     * 3. 关闭 OSSClient（释放资源）
     * 4. 拼接并返回文件的公网URL
     *
     * @param bytes      - 文件内容的字节数组（从 MultipartFile.getBytes() 获取）
     * @param objectName - OSS中的文件名（UUID + 扩展名）
     * @return 文件的公网访问URL
     *
     * 【URL格式】
     * https://{bucketName}.{endpoint}/{objectName}
     * 例：https://sky-take-out1220.oss-cn-beijing.aliyuncs.com/550e8400-...png
     */
    public String upload(byte[] bytes, String objectName) {

        // ========== Step 1: 创建OSSClient实例 ==========
        // 【注意】每次上传都创建新的OSSClient（改进点：可以复用连接池）
        // OSSClientBuilder 是阿里云SDK提供的建造者模式
        // 三个参数：访问域名、AccessKey ID、AccessKey Secret
        OSS ossClient = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);

        try {
            // ========== Step 2: 执行上传 ==========
            // putObject 三个参数：
            //   bucketName  - 存储桶（类似文件夹的概念）
            //   objectName  - 文件在OSS中的路径/名称
            //   inputStream - 文件内容的输入流
            //
            // ByteArrayInputStream：将字节数组包装为输入流
            // 【为什么用字节数组而不是直接传File】
            // MultipartFile 是内存中的临时文件，用 getBytes() 更方便
            // 不需要先保存到本地磁盘再上传
            ossClient.putObject(bucketName, objectName, new ByteArrayInputStream(bytes));

        } catch (OSSException oe) {
            // 【OSS服务端异常】
            // 请求到达了OSS服务，但被拒绝
            // 常见原因：Bucket不存在、权限不足、签名错误
            // 【问题】这里用 System.out.println 而不是 log，且异常被吞掉了
            System.out.println("Caught an OSSException, which means your request made it to OSS, "
                    + "but was rejected with an error response for some reason.");
            System.out.println("Error Message:" + oe.getErrorMessage());
            System.out.println("Error Code:" + oe.getErrorCode());
            System.out.println("Request ID:" + oe.getRequestId());
            System.out.println("Host ID:" + oe.getHostId());

        } catch (ClientException ce) {
            // 【客户端异常】
            // 请求没有到达OSS服务
            // 常见原因：网络不通、DNS解析失败、超时
            System.out.println("Caught an ClientException, which means the client encountered "
                    + "a serious internal problem while trying to communicate with OSS, "
                    + "such as not being able to access the network.");
            System.out.println("Error Message:" + ce.getMessage());

        } finally {
            // ========== Step 3: 释放资源 ==========
            // 【关键】OSSClient 持有HTTP连接，必须关闭
            // 如果不关闭，会导致连接泄漏，最终OOM
            if (ossClient != null) {
                ossClient.shutdown();
            }
        }

        // ========== Step 4: 拼接公网URL ==========
        // OSS文件访问URL固定规则：https://BucketName.Endpoint/ObjectName
        // 例：https://sky-take-out1220.oss-cn-beijing.aliyuncs.com/uuid.png
        //
        // 【注意】这里无论上传是否成功都会拼接URL返回
        // 如果上传失败了（catch中没有抛异常），会返回一个无法访问的URL（改进点之一）
        StringBuilder stringBuilder = new StringBuilder("https://");
        stringBuilder
                .append(bucketName)
                .append(".")
                .append(endpoint)
                .append("/")
                .append(objectName);

        log.info("文件上传到:{}", stringBuilder.toString());

        return stringBuilder.toString();
    }
}

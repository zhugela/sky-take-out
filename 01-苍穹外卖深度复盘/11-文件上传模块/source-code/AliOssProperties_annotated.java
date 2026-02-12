package com.sky.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 阿里云 OSS 配置属性类
 *
 * 【职责】
 * 自动绑定 application.yml 中以 "sky.alioss" 为前缀的配置到 Java 对象
 *
 * 【对应配置】
 * application.yml:
 * sky:
 *   alioss:
 *     endpoint: oss-cn-beijing.aliyuncs.com
 *     access-key-id: ${ALIOSS_ACCESS_KEY_ID}
 *     access-key-secret: ${ALIOSS_ACCESS_KEY_SECRET}
 *     bucket-name: sky-take-out1220
 *
 * 【绑定规则】
 * yml 中的 kebab-case（access-key-id）会自动绑定到 Java 的 camelCase（accessKeyId）
 * 这是 Spring Boot 的松绑定（Relaxed Binding）特性
 *
 * 【注解说明】
 * @Component：将类注册为 Spring Bean，可被扫描到
 * @ConfigurationProperties(prefix = "sky.alioss")：自动绑定配置
 * @Data：Lombok 自动生成 getter/setter/toString 等方法
 *
 * 【使用方式】
 * 1. OssConfiguration 中通过方法参数自动注入此 Bean
 * 2. 读取其中的4个字段，传给 AliOssUtil 的构造函数
 */
@Component
@ConfigurationProperties(prefix = "sky.alioss")
@Data
public class AliOssProperties {

    private String endpoint;        // OSS访问域名
                                    // 例: "oss-cn-beijing.aliyuncs.com"
                                    // 不同地域的OSS有不同的endpoint

    private String accessKeyId;     // 阿里云 AccessKey ID
                                    // 用于标识调用者身份
                                    // 【安全提醒】生产环境不应硬编码在yml中

    private String accessKeySecret; // 阿里云 AccessKey Secret
                                    // 用于签名请求，验证身份
                                    // 【安全提醒】绝对不能泄露

    private String bucketName;      // OSS存储桶名称
                                    // 例: "sky-take-out1220"
                                    // 类似于文件夹的概念，所有文件存在这个桶里
}

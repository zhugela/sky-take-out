package com.sky.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
/*
* @Component
@ConfigurationProperties(prefix = "sky.alioss")
@Data
public class AliOssProperties {
这个类会被 Spring 扫描成一个 Bean。

prefix = "sky.alioss" 表示绑定配置文件中以 sky.alioss 开头的属性，例如：

sky:
  alioss:
    endpoint: http://oss-cn-shanghai.aliyuncs.com
    accessKeyId: yourAccessKeyId
    accessKeySecret: yourAccessKeySecret
    bucketName: yourBucketName
Spring Boot 会把这些配置自动注入到 AliOssProperties 的字段中。

private String endpoint;
private String accessKeyId;
private String accessKeySecret;
private String bucketName;
定义了四个字段：

endpoint：OSS 的访问域名

accessKeyId：阿里云 Access Key ID

accessKeySecret：阿里云 Access Key Secret

bucketName：存储桶名称

*/
@Component
@ConfigurationProperties(prefix = "sky.alioss")
@Data
public class AliOssProperties {

    private String endpoint;
    private String accessKeyId;
    private String accessKeySecret;
    private String bucketName;

}

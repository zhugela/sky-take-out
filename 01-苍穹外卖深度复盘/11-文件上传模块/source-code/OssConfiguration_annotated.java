package com.sky.config;

import com.sky.properties.AliOssProperties;
import com.sky.utils.AliOssUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OSS 配置类 —— 创建 AliOssUtil Bean
 *
 * 【职责】
 * 将 AliOssProperties 中的配置参数注入到 AliOssUtil，创建可用的 Bean
 *
 * 【为什么需要这个配置类】
 * AliOssUtil 不是 @Component，不会被 Spring 自动扫描
 * 它需要4个构造参数（endpoint、accessKeyId、accessKeySecret、bucketName）
 * 这些参数来自 AliOssProperties，需要手动组装
 *
 * 【装配链路】
 * application.yml
 *       ↓ @ConfigurationProperties(prefix="sky.alioss")
 * AliOssProperties（自动绑定配置）
 *       ↓ 作为方法参数注入
 * OssConfiguration.aliOssUtil()（@Bean方法）
 *       ↓ new AliOssUtil(...)
 * AliOssUtil Bean（注册到Spring容器）
 *       ↓ @Autowired
 * CommonController（直接使用）
 */
@Configuration  // 标记为配置类，Spring启动时会扫描并执行其中的 @Bean 方法
@Slf4j
public class OssConfiguration {

    /**
     * 创建阿里云OSS工具类Bean
     *
     * 【@Bean】
     * 告诉Spring：这个方法的返回值是一个Bean，注册到容器中
     * 其他类可以通过 @Autowired 注入使用
     *
     * 【@ConditionalOnMissingBean】
     * 条件装配：只有当容器中没有 AliOssUtil 类型的 Bean 时才创建
     * 作用：
     * - 防止重复创建
     * - 方便测试时 Mock：测试中先注册一个Mock的AliOssUtil，这个就不会再创建了
     *
     * 【参数 aliOssProperties】
     * Spring 自动注入 AliOssProperties Bean
     * AliOssProperties 通过 @ConfigurationProperties 从 yml 中读取配置
     *
     * @param aliOssProperties 从 application.yml 自动绑定的OSS配置
     * @return AliOssUtil Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public AliOssUtil aliOssUtil(AliOssProperties aliOssProperties){
        log.info("开始创建阿里云文件上传工具类对象：{}", aliOssProperties);

        // 使用 @AllArgsConstructor 生成的全参构造器创建 AliOssUtil
        // 4个参数都从 AliOssProperties 中获取
        return new AliOssUtil(
                aliOssProperties.getEndpoint(),       // oss-cn-beijing.aliyuncs.com
                aliOssProperties.getAccessKeyId(),     // 从环境变量注入
                aliOssProperties.getAccessKeySecret(), // 从环境变量注入
                aliOssProperties.getBucketName()        // sky-take-out1220
        );
    }
}

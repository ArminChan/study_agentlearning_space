package com.cym.study.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    public OpenAPI learningOpenApi() {
        return new OpenAPI().info(new Info()
                .title("AI Agent Java 学习项目 API")
                .version("0.0.1-SNAPSHOT")
                .description("Spring AI / DeepSeek 学习接口：文本问答与保险案件材料摘要。"
                        + "在 Swagger UI 中执行接口会真实调用模型；材料摘要还需要 PostgreSQL。"));
    }
}

# Agent Learning

```text
study_agentlearning_space/
├── pom.xml                       # 根聚合项目，无业务代码
├── version/
│   └── pom.xml                   # 公共父 POM，管理 Java / Boot / AI 版本
└── agentLearning_spring_ai/
    ├── pom.xml                   # Web MVC、DeepSeek、MyBatis-Plus、PostgreSQL、Swagger UI 与测试
    └── src/                      # 从原项目迁入的源码和测试
```

根 POM 通过 modules 聚合两个模块；学习模块通过 parent 继承 version，
version 再继承 Spring Boot parent。聚合与继承是两个独立关系。
version 使用 packaging=pom，不生成 JAR，也不放业务依赖。

版本包括 Java 21、Spring Boot 4.0.9、Spring AI 2.0.2 和 MyBatis-Plus 3.5.17。
修改 Boot 版本请改 version/pom.xml 的 parent/version；修改 Spring AI、Java 或 MyBatis-Plus 版本请改其 properties。
业务模块只声明需要的依赖，不单独写版本号。
Swagger UI 使用 springdoc-openapi 3.0.3，同样在 version/pom.xml 统一管理；按[官方兼容表](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot)，Boot 4.0.x 对应 springdoc 3.0.x。

## IDEA

重新加载根 pom.xml，两个模块会自动导入。不要继续使用旧 spring-ai-demo 模块路径。
启动类：`agentLearning_spring_ai/src/main/java/com/cym/study/SpringAiApplication.java`。
最小配置：`agentLearning_spring_ai/src/main/resources/application.yml`。
在 IDEA 启动配置的 Environment variables 中设置 `DEEPSEEK_API_KEY`，运行启动类即可。
模型默认为 `deepseek-v4-flash`，可通过 `DEEPSEEK_MODEL` 覆盖；服务默认监听 8080。
材料摘要接口需要在运行配置中设置 `DB_PASSWORD`。默认连接本机 `127.0.0.1:5432/postgres`，用户名为 `postgres`。可用 `DB_URL` 与 `DB_USERNAME` 覆盖。

已有文本问答接口 `GET /ai/chat`。结构化输出练习见 [Spring AI 结构化输出入门（L3）](docs/Spring%20AI%20结构化输出入门（L3）.md)。

## Swagger 接口文档

在 IDEA 重新加载 Maven 项目，配置上述环境变量并启动 `SpringAiApplication` 后访问：

- Swagger UI：[http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- OpenAPI JSON：[http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)

页面包含 `/ai/chat`、`/ai/chat2`、`/ai/material-summary` 和 `/ai/tool-demo`，支持查看参数、响应结构及在线调用。
访问文档本身不会请求模型；点击 `Try it out` → `Execute` 会真实执行接口并调用 DeepSeek，材料摘要还会查询数据库。
如果修改服务端口或 context path，访问地址需相应调整。

`OpenApiConfig` 设置文档标题、版本和介绍；`application.yml` 的 `springdoc` 节点设置入口及扫描范围；
Controller 中的 `@Tag`、`@Operation`、`@Parameter` 和 `@ApiResponse` 补充中文说明。

## 工具调用入门（L4 前置）

新增 `GET /ai/tool-demo`，通过 `@Tool`、`@ToolParam` 和 `.tools(...)` 将数据库查询工具 `lookupDemoCase` 提供给 DeepSeek。
默认问题为“请调用工具查询 CASE-001 的材料，并根据结果回答”，工具复用 `CaseMaterialQuery`，检查演示身份 `demo-a` 的案件归属并读取 PostgreSQL 材料；可从 Swagger 页面调用，并通过 `[Tool demo]` 日志或断点观察工具实际执行。

完整代码讲解与手动观察步骤见 [Spring AI 工具调用入门（L4前置）](docs/Spring%20AI%20工具调用入门（L4前置）.md)。
此例未实现正式 L4 的执行次数、总时限及完整轨迹。同步新增工具单元测试和模拟工具调用链测试，实际验证结果见教程。

## 数据库 SQL

在现有 pgvector 数据库的查询窗口打开 [sql/](sql/) 中的文件，按阶段整份执行。已经初始化 G0 的学习库可以从后续阶段开始。

- G0 新库依次执行 [g0-schema.sql](sql/g0-schema.sql) 和 [g0-seed.sql](sql/g0-seed.sql)。
- G3 依次执行 [g3-schema.sql](sql/g3-schema.sql)、[g3-seed.sql](sql/g3-seed.sql)、[g3-vector-schema.sql](sql/g3-vector-schema.sql)。向量维度默认 1024，需要时在脚本内改成模型实际维度。执行后可以用 [g3-check.sql](sql/g3-check.sql) 核对。
- G4 执行 [g4-schema.sql](sql/g4-schema.sql)，按需执行 [g4-seed.sql](sql/g4-seed.sql) 导入确认样例，用 [g4-check.sql](sql/g4-check.sql) 核对运行、草稿和待办。

## 构建

在根目录执行：

```shell
mvn verify
```

只构建学习模块及其父项目：

```shell
mvn -pl agentLearning_spring_ai -am verify
```

后续新增模块：根 POM 的 modules 中加入目录，并让新模块继承 version/pom.xml。

# Spring AI 工具调用入门：查询 PostgreSQL（L4 前置）

2026-11-21，按用户要求把最初的内存案例改为数据库案例，并同步开发测试用例。目标是先看懂 @Tool、工具注册、模型请求和数据库查询的完整关系。正式 L4 的次数/时间上限及完整运行轨迹仍待补齐，不因本例完成就标记 L4 或 G2 通过。

## 1. 这个案例做什么

用户提问“查询 CASE-005 的材料”，DeepSeek 请求执行 lookupDemoCase。Spring AI 运行 Java 工具，工具通过现有 CaseMaterialQuery 查询 PostgreSQL，拿到材料后回传模型，再让模型整理成自然语言回答。

案件号由模型从问题中提取。归属身份由服务端现有查询服务固定为 demo-a，不是工具参数，模型不能通过传 ownerId 切换身份。这里沿用学习项目的演示身份，不代表已经实现登录认证。

## 2. 调用过程

```mermaid
sequenceDiagram
    participant U as 调用方
    participant C as ToolDemoController
    participant A as Spring AI
    participant M as DeepSeek
    participant T as DemoCaseTools
    participant S as CaseMaterialQuery
    participant D as PostgreSQL
    U->>C: GET /ai/tool-demo?message=查询 CASE-005 材料
    C->>A: 用户问题 + tools(demoCaseTools)
    A->>M: 提示词 + 工具说明和参数 Schema
    M-->>A: 请求 lookupDemoCase，caseId=CASE-005
    A->>T: 调用实际 Java 工具
    T->>T: 检查编号格式
    T->>S: findProvidedMaterials(CASE-005)
    S->>D: 检查案件号及 owner_id=demo-a
    D-->>S: 是否可查
    opt 案件可查
        S->>D: 按材料编码排序读取清单
        D-->>S: 材料列表（允许为空）
    end
    S-->>T: Optional 材料列表
    T-->>A: FOUND 或 NOT_FOUND 等结果
    A->>M: 回传工具结果
    M-->>A: 最终回答
    A-->>C: 文本
    C-->>U: HTTP 响应
```

这是预期链路。模型也可能不请求工具而直接回答；是否真的调用，要观察日志/断点或测试中的实际交互，不能只看最后一句话。

## 3. 文件与依赖

| 文件 | 责任 |
| --- | --- |
| `agentLearning_spring_ai/src/main/java/com/cym/study/tool/DemoCaseTools.java` | 参数检查、调用查询服务、把结果转换为工具返回文本 |
| `agentLearning_spring_ai/src/main/java/com/cym/study/controller/ToolDemoController.java` | 提供 HTTP 入口，注册工具并获取模型回答 |
| `agentLearning_spring_ai/src/main/java/com/cym/study/CaseMaterialQuery.java` | 复用已有案件归属与材料查询 |
| `agentLearning_spring_ai/src/main/java/com/cym/study/persistence/` | 复用现有 MyBatis-Plus / SQL 映射 |

沿用 Java 21、Boot 4.0.9、Spring AI 2.0.2、DeepSeek、MyBatis-Plus 与 PostgreSQL。现有依赖已包含所用能力，不新增依赖、不修改数据源配置、不执行初始化 SQL。本机用 2.0.2 JAR 的 javap 核对了 @Tool、@ToolParam、tools(Object...) 等签名。

## 4. 工具类完整代码

```java
package com.cym.study.tool;

import java.util.List;
import java.util.Optional;

import com.cym.study.CaseMaterialQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 工具调用入门：通过现有查询服务读取 PostgreSQL 合成材料，不执行写操作。
 */
@Component
public class DemoCaseTools {
    private static final Logger log = LoggerFactory.getLogger(DemoCaseTools.class);
    private final CaseMaterialQuery caseMaterialQuery;

    public DemoCaseTools(CaseMaterialQuery caseMaterialQuery) {
        this.caseMaterialQuery = caseMaterialQuery;
    }

    @Tool(name = "lookupDemoCase", description = "查询演示案件的已登记材料。"
            + "从数据库读取当前演示身份可访问的案件；不可访问或不存在时返回未找到，"
            + "案件存在但材料为空时说明暂无登记材料。需要查询案件材料时使用此工具。")
    public String lookupDemoCase(
            @ToolParam(description = "案件编号，格式为 CASE-加三位数字，例如 CASE-001") String caseId) {
        // 注解告诉模型怎样传参；Java 代码仍负责实际校验。
        if (caseId == null || !caseId.matches("CASE-\\d{3}")) {
            log.info("[Tool demo] lookupDemoCase 已执行，结果：INVALID_ARGUMENT");
            return "INVALID_ARGUMENT：案件编号格式应为 CASE-加三位数字，例如 CASE-001。";
        }
        // 身份固定在查询服务中，不能让模型通过工具参数指定或更换 ownerId。
        Optional<List<String>> materials = caseMaterialQuery.findProvidedMaterials(caseId);
        if (materials.isEmpty()) {
            log.info("[Tool demo] lookupDemoCase 已执行，结果：NOT_FOUND");
            return "NOT_FOUND：未找到当前演示身份可访问的案件，不能推测其材料。";
        }

        List<String> providedMaterials = materials.orElseThrow();
        log.info("[Tool demo] lookupDemoCase 已完成数据库查询，caseId={}，materialCount={}",
                caseId, providedMaterials.size());
        if (providedMaterials.isEmpty()) {
            return "FOUND：案件 %s 存在，已登记材料编码为 []，暂无登记材料。".formatted(caseId);
        }
        return "FOUND：案件 %s 已登记材料编码为 %s。数据来自 PostgreSQL 查询结果。"
                .formatted(caseId, providedMaterials);
    }
}
```

按顺序理解：

1. `@Component` 让 Spring 创建工具对象；构造方法注入现有 CaseMaterialQuery。它自身不会把工具发给模型。
2. `@Tool` 声明可供模型使用的方法，name 是工具名，description 解释用途和适用场景。
3. `@ToolParam` 描述输入参数，参与参数 Schema 的生成。它不代替 Java 对参数的实际检查。
4. 空值或编号格式错误，直接返回 INVALID_ARGUMENT，不访问查询服务。
5. `findProvidedMaterials(caseId)` 执行实际查询；工具不包含 SQL，也不重复实现案件归属规则。
6. Optional 为空时返回 NOT_FOUND；不区分对方能否访问和数据库是否有该案，避免工具暴露其他身份的材料。
7. Optional 有值但列表为空时，返回 FOUND 和“暂无登记材料”，不能误报为案件不存在。
8. 正常材料按查询服务返回的顺序回传模型；CASE-005 可以返回 MAT_A、MAT_C，而非固定写死 MAT_A。
9. 日志在查询成功返回后记录案件号和材料数量，便于定位真正的工具执行。数据库故障不被伪装为“未找到案件”。

`FOUND`、`NOT_FOUND`、`INVALID_ARGUMENT` 是本例工具结果标记，不是 HTTP 状态。工具返回 NOT_FOUND 后，模型仍可能用普通 HTTP 200 文本告诉用户“未找到可访问的案件”。

## 5. Controller 完整代码

```java
package com.cym.study.controller;

import com.cym.study.tool.DemoCaseTools;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "工具调用入门", description = "用 PostgreSQL 案件材料查询学习 Spring AI @Tool")
public class ToolDemoController {
    private final ChatClient chatClient;
    private final DemoCaseTools demoCaseTools;

    public ToolDemoController(ChatClient.Builder builder, DemoCaseTools demoCaseTools) {
        this.chatClient = builder.build();
        this.demoCaseTools = demoCaseTools;
    }

    @GetMapping(value = "/ai/tool-demo", produces = MediaType.TEXT_PLAIN_VALUE + ";charset=UTF-8")
    @Operation(summary = "工具调用最小案例", description = "向 DeepSeek 提供 lookupDemoCase 工具，"
            + "由模型请求工具，Java 校验参数与案件归属后查询 PostgreSQL 并回传结果。"
            + "是否调用以工具日志或断点为准。")
    public String chat(
            @Parameter(description = "向模型提出的问题", example = "请调用工具查询 CASE-001 的材料，并根据结果回答。")
            @RequestParam(name = "message", defaultValue = "请调用工具查询 CASE-001 的材料，并根据结果回答。")
            String message) {
        return chatClient.prompt()
                .system("你是工具调用学习助手。涉及案件材料时，先调用 lookupDemoCase，"
                        + "再依据工具结果用中文回答；未找到或参数错误时如实说明，不编造材料。"
                        + "非案件问题可以直接回答。")
                .user(message)
                // 只为本次请求提供工具；此处没有直接调用 lookupDemoCase 方法。
                .tools(demoCaseTools)
                .call()
                .content();
    }
}
```

最关键的是这段：

```java
chatClient.prompt()
        .system("提示模型先查询工具，再依据结果回答")
        .user(message)
        .tools(demoCaseTools)
        .call()
        .content();
```

- `.system(...)` 设置模型行为要求；提示词不保证模型一定调用。
- `.user(message)` 提供自然语言问题。
- `.tools(demoCaseTools)` 为本次请求注册该对象的 @Tool 方法，没有直接调用 lookupDemoCase。
- `.call().content()` 获取最终回答；Spring AI 协调模型的工具请求、Java 执行及工具结果回传。

如果 Controller 自己写 `demoCaseTools.lookupDemoCase("CASE-005")`，是程序固定调用方法；本例让模型生成工具请求。它们的数据查询代码可以一样，但调用决定来自不同位置。

## 6. 模型看到的是工具说明，不是 SQL

下面只用于理解，不是本次真实抓取的供应商报文：

```text
工具名称：lookupDemoCase
用途：查询当前演示身份可访问的案件材料
参数 Schema：caseId 为字符串，例如 CASE-005

模型提出请求：lookupDemoCase({"caseId":"CASE-005"})
Java 工具执行后返回：FOUND：案件 CASE-005 已登记材料编码为 [MAT_A, MAT_C]……
模型再依据结果回答。
```

模型不知道数据库连接密码，也不能直接连接 PostgreSQL。SQL、参数绑定、归属过滤和事务都在 Java 应用中执行。

## 7. 复用的 Service 和 Mapper 怎么参与

CaseMaterialQuery 的返回类型是 `Optional<List<String>>`：

| 返回值 | 语义 | 工具输出 |
| --- | --- | --- |
| Optional.empty() | 案件不存在或不属于 demo-a | NOT_FOUND |
| Optional.of(List.of()) | 案件存在且可查，但没有登记材料 | FOUND，暂无登记材料 |
| Optional.of(List.of("MAT_A", "MAT_C")) | 案件存在且有两种材料 | FOUND，具体材料编码 |

查询服务先通过 ClaimCaseMapper 按 case_id 和 owner_id 过滤，再通过 CaseMaterialMapper 查询 `case_material.material_type`，SQL 用参数绑定并 `ORDER BY material_type`。

该 Service 方法已有 `@Transactional(readOnly=true, isolation=REPEATABLE_READ)`。实际运行时通过 Spring 注入的 Service 代理调用，两次查询在同一事务快照下执行；工具得到列表后，查询方法返回，后续模型生成不在这个查询事务里。

## 8. 手动学习步骤

下面是操作参考，不代表本次已经真实联调。

1. 按原项目方式配置 DEEPSEEK_API_KEY 及数据库环境变量 DB_URL、DB_USERNAME、DB_PASSWORD。不要把密钥写入代码或笔记。
2. 使用现有合成学习库。若是新库，按 README 的 G0 SQL 顺序自行初始化；本次没有执行脚本、改动数据库。
3. 启动 SpringAiApplication，打开 [Swagger UI](http://localhost:8080/swagger-ui.html)，选择“工具调用入门”。
4. 调用 `/ai/tool-demo`，先查询 CASE-001，再查询 CASE-005，观察工具断点、数据库查询返回值与最终回答。

```bash
curl --get 'http://localhost:8080/ai/tool-demo' \
  --data-urlencode 'message=请调用工具查询 CASE-005 的材料，并根据结果回答。'
```

在 lookupDemoCase 和 CaseMaterialQuery.findProvidedMaterials 打断点，依次看 caseId、Optional 和材料列表。查询成功后的日志形如：

```text
[Tool demo] lookupDemoCase 已完成数据库查询，caseId=CASE-005，materialCount=2
```

这条日志只是示意，实际数量以数据库为准。它能证明 Java 工具走到了查询完成位置，但不是完整的模型工具请求报文和全链路轨迹。

## 9. 根据已有种子数据设计观察场景

以下来源于仓库 `sql/g0-seed.sql`，不是本次查询当前数据库的结果；如果你改过学习库，实际内容可能不同。

| 输入案件 | 种子数据中预期 | 应观察什么 |
| --- | --- | --- |
| CASE-001 | demo-a，MAT_A | 工具返回数据库材料，模型依据结果回答 |
| CASE-005 | demo-a，MAT_A、MAT_C | 参数正确传入，材料并非固定值 |
| CASE-006 | demo-a，无材料 | FOUND，暂无登记材料 |
| CASE-007 | 属于 demo-b | NOT_FOUND，不透露该案件材料 |
| CASE-999 | 种子数据中不存在 | 与不可访问一样返回 NOT_FOUND |
| abc | 编号格式错误 | 若模型确实调用，Java 拒绝且不查询；模型也可能先澄清 |

## 10. 本次同步编写的测试

### 工具单元测试：DemoCaseToolsTest

文件：`agentLearning_spring_ai/src/test/java/com/cym/study/tool/DemoCaseToolsTest.java`。

真实执行 DemoCaseTools，mock CaseMaterialQuery。这样可以独立验证工具如何校验参数和解释查询结果：

| 场景 | 断言 |
| --- | --- |
| null、空字符串、空格、abc、CASE-1 | INVALID_ARGUMENT，查询服务零交互 |
| CASE-005 返回多材料 | 工具返回来自查询的 MAT_A、MAT_C，并传递正确案件号 |
| CASE-006 返回空列表 | FOUND，明确暂无登记材料 |
| CASE-007 / CASE-999 返回空 Optional | NOT_FOUND，不含材料 |
| 查询服务抛异常 | 不把故障伪装成案件不存在 |

### 工具调用链测试：ToolDemoControllerTest

文件：`agentLearning_spring_ai/src/test/java/com/cym/study/ToolDemoControllerTest.java`。

真实执行 Controller、ChatClient 和 DemoCaseTools，mock ChatModel 与 CaseMaterialQuery，用 standalone MockMvc 发请求。

```text
第一次模拟模型响应：AssistantMessage.ToolCall，指定 lookupDemoCase 和参数
→ 框架找到真实 @Tool 方法并执行
→ 工具收到模拟查询结果
→ 框架将 ToolResponseMessage 发回模型
→ 第二次模拟模型响应：固定最终回答
→ MockMvc 检查 HTTP 响应
```

测试不是只给模型替身塞一句最终答案。它捕获第二次 Prompt，检查其中工具响应的 call ID、工具名、材料/状态，并验证查询服务收到了正确案件号、模型共调用两次。另有“不请求工具则不查询数据库”的场景。

这两组测试不连接真实数据库或 DeepSeek，因此不能证明数据库连接、SQL 归属过滤、事务隔离或模型真实选择工具的效果。CASE-007 的测试通过模拟查询服务返回空 Optional 来验证工具的拒绝结果处理，不等于执行过真实 owner 过滤 SQL。

### 针对本次测试的运行命令

```bash
mvn -pl agentLearning_spring_ai -am \
  '-Dtest=DemoCaseToolsTest,ToolDemoControllerTest' \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

本机 mvn 不在 PATH，可用 IDEA 的 Maven 或测试运行按钮。实际运行状态将在下方记录，不能把示例等同于通过结果。

## 11. 与正式 L4 的关系

2026-11-21 用户明确将本案例改为数据库查询，因此本次复用现有查询服务；原任务卡的“纯内存、不引入数据库”已按该要求调整。只读范围保留，不增加写操作。

仍待正式 L4 实现与验收：4 次工具执行上限、30 秒总时限及停止行为、完整工具请求/执行/回传轨迹、服务端演示身份下的真实归属与重复请求场景。当前先学习框架自动执行，不能用提示词来代替这些程序控制。

[Spring AI 官方工具调用说明](https://docs.spring.io/spring-ai/reference/api/tools.html)（在线版本会变化，API 以项目实际 2.0.2 依赖为准）。


## 12. 2026-11-21 本机验证结果

使用 JDK 21、IDEA 自带 Maven 3.9.16，在仓库根目录执行了针对本次新增测试的命令。工具单元测试 10 次、工具调用链测试 6 次，共 **16 次测试通过，0 失败、0 错误、0 跳过**，Maven BUILD SUCCESS。

```bash
mvn -o -pl agentLearning_spring_ai -am \
  '-Dtest=DemoCaseToolsTest,ToolDemoControllerTest' \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

报告在 `agentLearning_spring_ai/target/surefire-reports/` 中的 DemoCaseToolsTest 与 ToolDemoControllerTest 对应文件。本次只运行这两组测试；没有请求真实 DeepSeek、连接真实 PostgreSQL 或执行 SQL。代码与笔记本机未提交、未推送，真实联调与正式 L4 验收仍待进行。

### 从测试失败中学到的两点

第一，模型替身不能照抄 L3 的普通 ChatOptions。工具执行链需要支持工具回调的选项；本次初始化改为：

```java
when(model.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
```

普通 ChatOptions 不能承载本例的工具执行选项，会使模拟工具请求没有进入预期执行链。生产环境沿用 DeepSeek 的实际选项，不需要修改全局配置。

第二，中文纯文本响应明确使用 `text/plain;charset=UTF-8`。首轮测试暴露了未声明字符集时中文响应丢失的问题，已在本接口的 GetMapping 中修正；断言仍检查正确的中文文本，没有放宽为只检查 200。

最初离线运行因本机缺少此前新增的 springdoc 3.0.3 依赖而失败；联网解析现有依赖后再离线运行通过。没有为解决缓存问题修改 POM 版本。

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

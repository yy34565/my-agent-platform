package com.example.myagent.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 本地确定性计算工具：用于验证工具注册与 Function Calling 链路（不依赖外部网络）
 */
@Slf4j
@Component
public class SimpleInterestTool implements BaseTool {

    @Tool(name = "simple_interest_calculator",
            description = "计算单利利息和本息合计。参数：本金（元）、年利率（百分数，如 3.5 表示 3.5%）、年数")
    public String calculate(@ToolParam(description = "本金，单位元") double principal,
                            @ToolParam(description = "年利率，百分数，例如 3.5 表示 3.5%") double annualRatePercent,
                            @ToolParam(description = "存款或借款年数") double years) {
        log.info("[Tool调用] simple_interest_calculator, principal={}, rate={}%, years={}",
                principal, annualRatePercent, years);
        double interest = principal * (annualRatePercent / 100.0) * years;
        return String.format("本金 %.2f 元，年利率 %.2f%%，期限 %.2f 年：单利利息 %.2f 元，本息合计 %.2f 元",
                principal, annualRatePercent, years, interest, principal + interest);
    }
}

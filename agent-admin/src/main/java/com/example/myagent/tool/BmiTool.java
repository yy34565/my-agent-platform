package com.example.myagent.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class BmiTool implements BaseTool{
    @Tool(name="bmi_calculate",
            description = "根据身高（厘米）和体重（公斤）计算BMI指数并给出体重分类")
    public String calculate(@ToolParam(description = "身高，单位厘米") double heightCm,
                            @ToolParam(description = "体重，单位公斤") double weightKg){
        log.info("[Tool调用] bmi_calculate, heightCm={},weight={}",heightCm,weightKg);
        double heightM=heightCm/100.00;
        double bmi=weightKg/(heightM*heightM);
        String level=bmi <18.5 ? "偏瘦" : bmi < 24 ? "正常" : bmi <28 ? "超重" : "肥胖";
        return String .format("身高 %.1f cm,体重 %1.f kg。 BMI= %.2f,分类：%s",heightCm,weightKg,bmi,level);
    }
}

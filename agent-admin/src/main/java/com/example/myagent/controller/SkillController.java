package com.example.myagent.controller;

import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.domain.AiSkill;
import com.example.myagent.service.SkillRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 动态技能管理：查看已热加载的 SKILL.md 技能，支持手动触发扫描
 */
@RestController
@RequestMapping("/api/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillRegistry skillRegistry;

    @GetMapping
    public CommonResult<List<AiSkill>> list() {
        return CommonResult.success(skillRegistry.listSkills());
    }

    @PostMapping("/refresh")
    public CommonResult<String> refresh() {
        skillRegistry.refresh();
        return CommonResult.success("已重新扫描目录：" + skillRegistry.getSkillsDir());
    }
}

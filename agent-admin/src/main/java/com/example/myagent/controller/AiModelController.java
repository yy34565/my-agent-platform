package com.example.myagent.controller;

import com.example.myagent.common.exception.ServiceException;
import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.domain.AiModel;
import com.example.myagent.service.AiModelService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * AI 模型管理：第一个打通 MySQL 的 CRUD 接口
 */
@RestController
@RequestMapping("/api/models")
public class AiModelController {

    @Resource
    private AiModelService modelService;

    @GetMapping
    public Mono<CommonResult<List<AiModel>>> list() {
        return Mono.just(CommonResult.success(modelService.list()));
    }

    @GetMapping("/{id}")
    public Mono<CommonResult<AiModel>> get(@PathVariable Long id) {
        AiModel model = modelService.getById(id);
        if (model == null) {
            throw new ServiceException(404, "模型不存在: " + id);
        }
        return Mono.just(CommonResult.success(model));
    }

    @PostMapping
    public Mono<CommonResult<Long>> create(@RequestBody AiModel model) {
        model.setId(null);
        modelService.save(model);
        return Mono.just(CommonResult.success(model.getId()));
    }

    @PutMapping("/{id}")
    public Mono<CommonResult<Boolean>> update(@PathVariable Long id, @RequestBody AiModel model) {
        model.setId(id);
        return Mono.just(CommonResult.success(modelService.updateById(model)));
    }

    @DeleteMapping("/{id}")
    public Mono<CommonResult<Boolean>> delete(@PathVariable Long id) {
        return Mono.just(CommonResult.success(modelService.removeById(id)));
    }
}

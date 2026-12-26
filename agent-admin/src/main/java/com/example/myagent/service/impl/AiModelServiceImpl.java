package com.example.myagent.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.myagent.domain.AiModel;
import com.example.myagent.mapper.AiModelMapper;
import com.example.myagent.service.AiModelService;
import org.springframework.stereotype.Service;

/**
 * AI 模型服务实现
 */
@Service
public class AiModelServiceImpl extends ServiceImpl<AiModelMapper, AiModel> implements AiModelService {
}

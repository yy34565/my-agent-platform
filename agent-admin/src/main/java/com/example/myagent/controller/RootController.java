package com.example.myagent.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.reactive.result.view.Rendering;
import reactor.core.publisher.Mono;

/**
 * 根路径重定向到统一控制台首页 index.html
 */
@Controller
public class RootController {

    @GetMapping("/")
    public Mono<Rendering> index() {
        return Mono.just(Rendering.redirectTo("/index.html").build());
    }
}

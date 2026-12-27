package com.example.myagent.config;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Vue3 History 路由前端兼容过滤器：
 * 对 /dashboard、/chat、/knowledge 等无扩展名的页面路径，内部转发到 /index.html，
 * 保证浏览器直接刷新任意前端路由都能正常加载单页应用；/api/**、/legacy/** 与带扩展名的静态资源不受影响。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class SpaWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        // 入口 HTML 禁止缓存，避免重新构建后浏览器仍加载旧版 js 白屏
        if (path.equals("/") || path.equals("/index.html")) {
            exchange.getResponse().getHeaders().setCacheControl(
                    org.springframework.http.CacheControl.noStore().mustRevalidate());
        }
        if (!HttpMethod.GET.equals(exchange.getRequest().getMethod())
                || path.equals("/")
                || path.startsWith("/api/")
                || path.startsWith("/legacy/")
                || path.startsWith("/assets/")
                || path.contains(".")) {
            return chain.filter(exchange);
        }
        ServerHttpRequest mutated = exchange.getRequest().mutate().path("/index.html").build();
        return chain.filter(exchange.mutate().request(mutated).build());
    }
}

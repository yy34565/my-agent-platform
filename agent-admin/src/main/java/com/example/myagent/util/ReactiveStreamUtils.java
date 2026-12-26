package com.example.myagent.util;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 响应式长连接流容错工具
 */
public class ReactiveStreamUtils {

    /**
     * 为 SSE 业务流挂载心跳保活脉冲，防止 Nginx / SLB 代理闲置超时掐断长连接。
     * <p>
     * publish(shared -> ...) 保证业务流只被订阅一次；主业务流结束（完成或出错）时，
     * takeUntilOther 立即取消心跳定时器，避免 Flux.interval 泄漏。
     *
     * @param sourceStream 原始业务流
     * @param interval     心跳间隔（如 15 秒）
     * @param pingSupplier 心跳帧生成器
     */
    public static <T> Flux<T> attachKeepAlivePing(Flux<T> sourceStream,
                                                  Duration interval,
                                                  Supplier<T> pingSupplier) {
        return sourceStream.publish(shared -> {
            Flux<T> heartbeatStream = Flux.interval(interval)
                    .map(tick -> pingSupplier.get())
                    .takeUntilOther(shared.ignoreElements().then(Mono.just(true)));
            return Flux.merge(shared, heartbeatStream);
        });
    }
}

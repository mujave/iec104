package com.github.mujave.iec104.core.link;

import io.netty.channel.Channel;

/**
 * 按 Channel 创建 {@link LinkEventListener} 的工厂。
 * <p>
 * 服务端可接受多个客户端连接，每个连接需要独立的监听器实例（例如携带对端地址做日志），
 * 通过本工厂在 {@code initChannel} 时按通道创建。
 */
public interface LinkEventListenerFactory {

    LinkEventListener create(Channel channel);
}

package com.github.mujave.iec104.core.net;

import com.github.mujave.iec104.core.constant.ChannelState;
import com.github.mujave.iec104.core.link.Iec104LinkHandler;
import io.netty.util.AttributeKey;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 一个 TCP 连接通道就是一个 channel，每个 channel 可定义一些参数，参数名即 AttributeKey。
 * <p>
 * 链路状态机模式下，序号 V(S)/V(R) 与状态已收归 {@link Iec104LinkHandler} 管理，
 * 业务侧通过 {@link #LINK_HANDLER_KEY} 获取处理器并调用 {@link Iec104LinkHandler#send}
 * 发送帧；旧的 S_NO/R_NO/STATE_KEY 仅保留二进制兼容。
 *
 * @author 张雨
 * @date 2023/11/27 14:10
 */
public class ChannelAttributeKey {
    /** 链路状态机处理器（状态机模式下由初始化器自动写入） */
    public static final AttributeKey<Iec104LinkHandler> LINK_HANDLER_KEY =
            AttributeKey.valueOf("iec104-link-handler");

    /** @deprecated 链路状态已由 {@link com.github.mujave.iec104.core.link.LinkState} 管理 */
    @Deprecated
    public static final AttributeKey<ChannelState> STATE_KEY = AttributeKey.valueOf("state");
    /** 保留兼容，未使用 */
    @Deprecated
    public static final AttributeKey<Short> ASDU_ADDRESS = AttributeKey.valueOf("asdu");
    /** 保留兼容，未使用 */
    @Deprecated
    public static final AttributeKey<String> REMOTE_IP = AttributeKey.valueOf("remote-ip");
    /** @deprecated 发送序号已由 {@link Iec104LinkHandler} 的 V(S) 管理 */
    @Deprecated
    public static final AttributeKey<AtomicInteger> S_NO = AttributeKey.valueOf("s");
    /** @deprecated 接收序号已由 {@link Iec104LinkHandler} 的 V(R) 管理 */
    @Deprecated
    public static final AttributeKey<AtomicInteger> R_NO = AttributeKey.valueOf("n");

}

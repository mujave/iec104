package com.github.mujave.iec104.core.link;

import com.github.mujave.iec104.core.parser.frame.AIec104Frame;

/**
 * 链路状态机回调接口。
 * <p>
 * 业务侧只需实现 {@link #onFrame(AIec104Frame)} 来处理 ASDU，
 * 序号递增、窗口确认、STARTDT/STOPDT 握手和 t1/t2/t3 定时器全部由状态机负责。
 */
public interface LinkEventListener {

    /** 收到一帧有效 I 帧（序号校验已通过），业务分发入口 */
    void onFrame(AIec104Frame frame);

    /** 链路状态发生迁移时通知 */
    default void onStateChanged(LinkState oldState, LinkState newState) {
    }

    /** 协议错误或超时，连接即将关闭 */
    default void onError(String message, Throwable cause) {
    }

    /** 连接已关闭，所有定时器已取消 */
    default void onClosed() {
    }
}

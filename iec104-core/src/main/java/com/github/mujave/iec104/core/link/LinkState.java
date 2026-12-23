package com.github.mujave.iec104.core.link;

/**
 * IEC 104 链路控制状态。
 * <p>
 * 状态迁移由帧事件驱动：
 * <pre>
 * CLOSED --TCP连接--> WAIT_STARTDT_ACT(服务端) / WAIT_STARTDT_CON(客户端主动启动)
 * WAIT_STARTDT_ACT --STARTDT_C--> ACTIVE (回 STARTDT_V)
 * WAIT_STARTDT_CON --STARTDT_V--> ACTIVE
 * ACTIVE --STOPDT_C(本端发起)--> STOPDT_PENDING --STOPDT_V--> STOPPED
 * ACTIVE --STOPDT_C(对端发起)--> STOPDT_PENDING (补 S 帧，等本端未确认 I 帧清空后回 STOPDT_V) --> STOPPED
 * STOPPED --STARTDT_C/V--> ACTIVE
 * 任一状态 --异常/超时--> CLOSED
 * </pre>
 */
public enum LinkState {
    /** 通道未建立或已关闭 */
    CLOSED,
    /** 服务端已接受连接，等待对端 STARTDT_C */
    WAIT_STARTDT_ACT,
    /** 客户端已发 STARTDT_C，等待对端 STARTDT_V */
    WAIT_STARTDT_CON,
    /** 数据传输激活，可收发 I/S/U 帧 */
    ACTIVE,
    /** 停传收尾中，等待未确认 I 帧清空后再回 STOPDT_V */
    STOPDT_PENDING,
    /** 数据传输已停止，仅处理 U 帧控制 */
    STOPPED
}

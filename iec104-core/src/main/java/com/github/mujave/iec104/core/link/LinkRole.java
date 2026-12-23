package com.github.mujave.iec104.core.link;

/**
 * 链路角色，决定连接建立后的初始状态与 STARTDT 握手方向。
 */
public enum LinkRole {
    /** 主站/客户端：连接建立后主动发送 STARTDT_C，等待 STARTDT_V */
    CLIENT,
    /** 子站/服务端：连接建立后等待对端 STARTDT_C，收到后回 STARTDT_V */
    SERVER
}

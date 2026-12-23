package com.github.mujave.iec104.core.link;

/**
 * IEC 104 链路层参数（单位：毫秒）。
 * <ul>
 * <li>k：已发送但未收到确认的 I 帧最大数量，默认 12</li>
 * <li>w：已接收但未确认的 I 帧达到该值时立即发 S 帧，默认 8</li>
 * <li>t1：等待确认的最长时间，超时关闭连接，默认 15000ms</li>
 * <li>t2：无数据报文时发送 S 帧的最长时间，默认 10000ms</li>
 * <li>t3：空闲时发送 TESTFR_C 的最长时间，默认 20000ms</li>
 * </ul>
 */
public final class Iec104LinkConfig {

    public static final int DEFAULT_K = 12;
    public static final int DEFAULT_W = 8;
    public static final int DEFAULT_T1 = 15_000;
    public static final int DEFAULT_T2 = 10_000;
    public static final int DEFAULT_T3 = 20_000;

    private final int k;
    private final int w;
    private final int t1;
    private final int t2;
    private final int t3;

    public Iec104LinkConfig() {
        this(DEFAULT_K, DEFAULT_W, DEFAULT_T1, DEFAULT_T2, DEFAULT_T3);
    }

    public Iec104LinkConfig(int k, int w, int t1, int t2, int t3) {
        if (k < 1 || k > 32767) {
            throw new IllegalArgumentException("k 必须在 1..32767 之间");
        }
        if (w < 1 || w > k) {
            throw new IllegalArgumentException("w 必须在 1..k 之间");
        }
        if (t1 <= 0 || t2 <= 0 || t3 <= 0 || t2 >= t1 || t3 <= t1) {
            throw new IllegalArgumentException("定时器需满足 t2 < t1 < t3 且均为正数");
        }
        this.k = k;
        this.w = w;
        this.t1 = t1;
        this.t2 = t2;
        this.t3 = t3;
    }

    public int getK() {
        return k;
    }

    public int getW() {
        return w;
    }

    public int getT1() {
        return t1;
    }

    public int getT2() {
        return t2;
    }

    public int getT3() {
        return t3;
    }
}

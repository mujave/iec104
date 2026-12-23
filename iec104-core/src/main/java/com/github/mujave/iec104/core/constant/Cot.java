package com.github.mujave.iec104.core.constant;

/**
 * 传送原因枚举
 */
public enum Cot {
    NO_USE(0x00, "未用"),
    PER_CYC(0x01, "周期、循环"),
    BACK(0x02, "背景扫描"),
    SPONT(0x03, "突发(自发)"),
    START_ACT(0x04, "初始化完成"),
    REQ(0x05, "请求或者被请求"),
    ACT(0x06, "激活"),
    ACTCON(0x07, "激活确认"),
    DEACT(0x08, "停止激活"),
    DEACTCON(0x09, "停止激活确认"),
    ACTTERM(0x0a, "激活终止"),
    FILE_TRANS(0x0d, "文件传输"),
    INTROGEN(0x14, "响应站召唤"),
    INTROGEN_GROUP_1(0x15, "响应第1组召唤"),
    INTROGEN_GROUP_2(0x16, "响应第2组召唤"),
    INTROGEN_GROUP_3(0x17, "响应第3组召唤"),
    INTROGEN_GROUP_4(0x18, "响应第4组召唤"),
    INTROGEN_GROUP_5(0x19, "响应第5组召唤"),
    INTROGEN_GROUP_6(0x1a, "响应第6组召唤"),
    INTROGEN_GROUP_7(0x1b, "响应第7组召唤"),
    INTROGEN_GROUP_8(0x1c, "响应第8组召唤"),
    INTROGEN_GROUP_9(0x1d, "响应第9组召唤"),
    INTROGEN_GROUP_10(0x1e, "响应第10组召唤"),
    INTROGEN_GROUP_11(0x1f, "响应第11组召唤"),
    INTROGEN_GROUP_12(0x20, "响应第12组召唤"),
    INTROGEN_GROUP_13(0x21, "响应第13组召唤"),
    INTROGEN_GROUP_14(0x22, "响应第14组召唤"),
    INTROGEN_GROUP_15(0x23, "响应第15组召唤"),
    INTROGEN_GROUP_16(0x24, "响应第16组召唤"),
    REQ_COUNTER_GENERAL(0x25, "响应总电度召唤"),
    REQ_COUNTER_GROUP_1(0x26, "响应第1组电度召唤"),
    REQ_COUNTER_GROUP_2(0x27, "响应第2组电度召唤"),
    REQ_COUNTER_GROUP_3(0x28, "响应第3组电度召唤"),
    REQ_COUNTER_GROUP_4(0x29, "响应第4组电度召唤"),
    UNKNOWN_TYPE_ID(0x2c, "未知的类型标识"),
    UNKNOWN_COT(0x2d, "未知的传送原因"),
    UNKNOWN_COMMON_ADDRESS(0x2e, "未知的ASDU公共地址"),
    UNKNOWN_IOA(0x2f, "未知的信息对象地址");

    private short code;
    private String name;

    Cot(int code, String name) {
        this.code = (short) code;
        this.name = name;
    }

    public static Cot valueOfCode(short code) {
        for (Cot value : Cot.values()) {
            if (value.code == code) {
                return value;
            }
        }
        return null;
    }

    public String getName() {
        return name;
    }

    public short getCode() {
        return code;
    }

    @Override
    public String toString() {
        return String.format("%s<%s>", name(), name);
    }
}

package com.github.mujave.iec104.core.parser;

/**
 * IEC 104 ASDU 字段长度配置。
 * <p>
 * 国标 DL/T634.5104-2009 默认 CoT 2 字节、公共地址 2 字节、信息对象地址 3 字节，
 * 但不同厂家/省网规约细则存在 CoT 1 字节、公共地址 1 字节、IOA 2 字节等变体。
 * 本配置仅影响 ASDU 头的解析与编码，APCI（6 字节）和 TI（1 字节）为协议固定值。
 * <pre>
 * APDU = 68H + LEN + APCI(4) + [TI(1) + SQ/NUM(1) + CoT(1..2) + CA(1..2) + (IOA(1..4) + 值)...]
 * </pre>
 */
public final class Iec104ProtocolConfig {

    /** 默认配置：CoT 2 字节、公共地址 2 字节、IOA 3 字节 */
    public static final Iec104ProtocolConfig DEFAULT = new Iec104ProtocolConfig();

    private final int cotFieldLength;
    private final int commonAddressFieldLength;
    private final int ioaFieldLength;

    /** 信息体起始偏移（APCI 6 + TI 1 + VSQ 1 + CoT + CA），默认 12 */
    private final int infoStart;
    /** 首个元素的值起始偏移（infoStart + IOA 长度），默认 15 */
    private final int valueStart;

    public Iec104ProtocolConfig() {
        this(2, 2, 3);
    }

    public Iec104ProtocolConfig(int cotFieldLength, int commonAddressFieldLength, int ioaFieldLength) {
        if (cotFieldLength != 1 && cotFieldLength != 2) {
            throw new IllegalArgumentException("传送原因 CoT 长度只能为 1 或 2");
        }
        if (commonAddressFieldLength != 1 && commonAddressFieldLength != 2) {
            throw new IllegalArgumentException("ASDU 公共地址长度只能为 1 或 2");
        }
        if (ioaFieldLength < 1 || ioaFieldLength > 4) {
            throw new IllegalArgumentException("信息对象地址 IOA 长度必须在 1..4 之间");
        }
        this.cotFieldLength = cotFieldLength;
        this.commonAddressFieldLength = commonAddressFieldLength;
        this.ioaFieldLength = ioaFieldLength;
        this.infoStart = 6 + 2 + cotFieldLength + commonAddressFieldLength;
        this.valueStart = infoStart + ioaFieldLength;
    }

    public int getCotFieldLength() {
        return cotFieldLength;
    }

    public int getCommonAddressFieldLength() {
        return commonAddressFieldLength;
    }

    public int getIoaFieldLength() {
        return ioaFieldLength;
    }

    public int getInfoStart() {
        return infoStart;
    }

    public int getValueStart() {
        return valueStart;
    }

    /** 是否包含 CoT 第二字节（发起方地址） */
    public boolean hasOriginatorAddress() {
        return cotFieldLength == 2;
    }

    @Override
    public String toString() {
        return "Iec104ProtocolConfig{CoT=" + cotFieldLength
                + "B, CA=" + commonAddressFieldLength
                + "B, IOA=" + ioaFieldLength + "B}";
    }
}

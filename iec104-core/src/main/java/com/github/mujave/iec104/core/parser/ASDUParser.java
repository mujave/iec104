package com.github.mujave.iec104.core.parser;

import cn.hutool.core.util.ByteUtil;
import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;

/**
 * ASDU 解析器。
 * <p>
 * ASDU 头部各字段长度由 {@link Iec104ProtocolConfig} 控制：
 * <pre>
 * | TI(1) | SQ+NUM(1) | COT(1..2) | CA(1..2) | (IOA(1..4) + InfoElement)... |
 * </pre>
 *
 * @author 张雨
 * @date 2023/11/23 11:17
 */
class ASDUParser implements Parser {

    private final Iec104ProtocolConfig config;

    ASDUParser() {
        this(Iec104ProtocolConfig.DEFAULT);
    }

    ASDUParser(Iec104ProtocolConfig config) {
        this.config = config == null ? Iec104ProtocolConfig.DEFAULT : config;
    }

    Iec104ProtocolConfig getConfig() {
        return config;
    }

    @Override
    public ASDUFrame analysis(byte[] msg) throws ParserException {
        if (msg == null || msg.length < config.getInfoStart()) {
            throw new ParserException("ASDU报文长度不足");
        }

        // 解析类型标识符 (TI)
        Ti ti = Ti.valueOfCode((short) (msg[6] & 0xff));
        if (ti == null) {
            throw new ParserException("无法识别的类型标识符TI: " + (msg[6] & 0xff));
        }

        // 解析传输原因 (COT) - 取低 6 位
        Cot cot = Cot.valueOfCode((short) (msg[8] & 0x3f));
        if (cot == null) {
            throw new ParserException("无法识别的传送原因COT: " + (msg[8] & 0x3f));
        }

        int originator = config.hasOriginatorAddress() ? (msg[9] & 0xff) : 0;
        int caOffset = 8 + config.getCotFieldLength();
        int commonAddress = parseLittleEndian(msg, caOffset, config.getCommonAddressFieldLength());

        ASDUFrame res = ASDUFrame.builder()
                .ti(ti)                                    // 类型标识符
                .sq((msg[7] & 0x80) == 128)                // SQ: 地址连续标志 (bit 7)
                .number((short) (msg[7] & 0x7f))           // NUM: 信息元素个数 (bit 0-6)
                .t((msg[8] & 0x80) == 128)                 // T: 测试位 (bit 7)
                .p_n((msg[8] & 0x40) == 64)                // P/N: 确认位 (bit 6)
                .cot(cot)                                  // 传输原因
                .originatorAddress((short) originator)     // 发起方地址（CoT 第二字节，CoT=1 时为 0）
                .address((short) commonAddress)            // ASDU 公共地址
                .config(config)
                .build();

        res.wrapperInfo(msg, config);
        return res;
    }

    private static int parseLittleEndian(byte[] msg, int offset, int length) {
        int value = 0;
        for (int i = 0; i < length; i++) {
            value |= (msg[offset + i] & 0xff) << (8 * i);
        }
        return value;
    }
}

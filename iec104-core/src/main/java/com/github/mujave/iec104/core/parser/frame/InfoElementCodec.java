package com.github.mujave.iec104.core.parser.frame;

import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.ParserException;

import java.util.List;

public interface InfoElementCodec {

    Ti getTi();

    List<Ti> getSupportedTis();

    /** 使用默认字段长度配置解析（兼容旧调用） */
    default List<InfoElement> decode(byte[] msg, ASDUFrame frame) throws ParserException {
        return decode(msg, frame, Iec104ProtocolConfig.DEFAULT);
    }

    /** 按指定字段长度配置解析；自定义 codec 可只实现旧方法，默认委托到旧方法 */
    default List<InfoElement> decode(byte[] msg, ASDUFrame frame, Iec104ProtocolConfig config) throws ParserException {
        return decode(msg, frame);
    }

    /**
     * 将信息元素集编码为信息体字节（不含 IOA 与 ASDU 头）。
     * 默认实现抛出 UnsupportedOperationException，由各具体编解码器按 decode 的逆过程实现。
     */
    default byte[] encode(List<InfoElement> elements, ASDUFrame frame) throws ParserException {
        throw new UnsupportedOperationException("该类型标识符暂不支持编码: " + frame.getTi());
    }

    /** 按指定字段长度配置编码（IOA 由 ASDUFrame 负责，默认委托到旧方法） */
    default byte[] encode(List<InfoElement> elements, ASDUFrame frame, Iec104ProtocolConfig config) throws ParserException {
        return encode(elements, frame);
    }
}

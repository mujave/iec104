package com.github.mujave.iec104.core.parser.frame.codec;

import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AbstractInfoElementCodec;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.InfoElement;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SetParameterCodec extends AbstractInfoElementCodec {

    private final Ti ti;

    public SetParameterCodec(Ti ti) {
        this.ti = ti;
    }

    @Override
    public List<Ti> getSupportedTis() {
        return Collections.singletonList(ti);
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame) throws ParserException {
        return decode(msg, frame, Iec104ProtocolConfig.DEFAULT);
    }

    @Override
    public List<InfoElement> decode(byte[] msg, ASDUFrame frame, Iec104ProtocolConfig config) throws ParserException {
        int infoStart = config.getInfoStart();
        int ioaLen = config.getIoaFieldLength();
        int valueStart = config.getValueStart();

        switch (ti) {
            case C_SE_NB_1: {
                int requiredLen = valueStart + 3; // 2 字节值 + 1 字节 QOS
                assertLength(msg, requiredLen, "C_SE_NB_1长度不足,需要" + requiredLen + "字节");
                frame.setQos((short) (msg[valueStart + 2] & 0xff));
                return Collections.singletonList(
                    InfoElement.<Short>builder()
                        .address(parseAddress(msg, infoStart, ioaLen))
                        .value(parseShort(msg, valueStart))
                        .build()
                );
            }
            case C_SE_NC_1: {
                int requiredLen = valueStart + 5; // 4 字节值 + 1 字节 QOS
                assertLength(msg, requiredLen, "C_SE_NC_1长度不足,需要" + requiredLen + "字节");
                frame.setQos((short) (msg[valueStart + 4] & 0xff));
                return Collections.singletonList(
                    InfoElement.<Float>builder()
                        .address(parseAddress(msg, infoStart, ioaLen))
                        .value(parseFloat(msg, valueStart))
                        .build()
                );
            }
            case C_SE_NA_2: {
                List<InfoElement> elements = new ArrayList<>();
                short number = frame.getNumber();
                int requiredLen = infoStart + number * (ioaLen + 4) + 1;
                assertLength(msg, requiredLen, "C_SE_NA_2长度不足,需要" + requiredLen + "字节,实际" + msg.length + "字节");
                for (int i = 0; i < number; i++) {
                    int objectStart = infoStart + i * (ioaLen + 4);
                    elements.add(InfoElement.<Float>builder()
                        .address(parseAddress(msg, objectStart, ioaLen))
                        .value(parseFloat(msg, objectStart + ioaLen))
                        .build());
                }
                frame.setQos((short) (msg[msg.length - 1] & 0xff));
                return elements;
            }
            default:
                throw new ParserException("不支持的设置参数类型: " + ti.name());
        }
    }

    @Override
    public byte[] encode(List<InfoElement> elements, ASDUFrame frame) throws ParserException {
        if (elements == null || elements.isEmpty()) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (InfoElement element : elements) {
            if (ti == Ti.C_SE_NB_1) {
                byte[] val = writeShort(intValue(element.getValue()));
                out.write(val, 0, val.length);
            } else if (ti == Ti.C_SE_NC_1 || ti == Ti.C_SE_NA_2) {
                byte[] val = writeFloat(element.getValue());
                out.write(val, 0, val.length);
            } else {
                throw new ParserException("不支持的设置参数类型: " + ti.name());
            }
        }
        return out.toByteArray();
    }
}

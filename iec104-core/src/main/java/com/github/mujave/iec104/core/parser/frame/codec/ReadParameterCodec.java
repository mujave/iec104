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

public class ReadParameterCodec extends AbstractInfoElementCodec {

    private final Ti ti;

    public ReadParameterCodec(Ti ti) {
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

        if (ti == Ti.C_RD_NA_1) {
            int requiredLen = valueStart + 4;
            assertLength(msg, requiredLen, "C_RD_NA_1长度不足,需要" + requiredLen + "字节");
            return Collections.singletonList(
                InfoElement.<Float>builder()
                    .address(parseAddress(msg, infoStart, ioaLen))
                    .value(parseFloat(msg, valueStart))
                    .build()
            );
        } else if (ti == Ti.C_RD_NA_2) {
            List<InfoElement> elements = new ArrayList<>();
            short number = frame.getNumber();
            int requiredLen = infoStart + number * (ioaLen + 4);
            assertLength(msg, requiredLen, "C_RD_NA_2长度不足,需要" + requiredLen + "字节,实际" + msg.length + "字节");
            for (int i = 0; i < number; i++) {
                int objectStart = infoStart + i * (ioaLen + 4);
                elements.add(InfoElement.<Float>builder()
                    .address(parseAddress(msg, objectStart, ioaLen))
                    .value(parseFloat(msg, objectStart + ioaLen))
                    .build());
            }
            return elements;
        }
        throw new ParserException("不支持的读参数类型: " + ti.name());
    }

    @Override
    public byte[] encode(List<InfoElement> elements, ASDUFrame frame) throws ParserException {
        if (elements == null || elements.isEmpty()) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (InfoElement element : elements) {
            byte[] val = writeFloat(element.getValue());
            out.write(val, 0, val.length);
        }
        return out.toByteArray();
    }
}

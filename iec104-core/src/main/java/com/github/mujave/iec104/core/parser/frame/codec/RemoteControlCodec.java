package com.github.mujave.iec104.core.parser.frame.codec;

import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AbstractInfoElementCodec;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.DoublePointRemoteControl;
import com.github.mujave.iec104.core.parser.frame.InfoElement;
import com.github.mujave.iec104.core.parser.frame.RemoteDebug;
import com.github.mujave.iec104.core.parser.frame.SinglePointRemoteControl;

import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.List;

public class RemoteControlCodec extends AbstractInfoElementCodec {

    private final Ti ti;

    public RemoteControlCodec(Ti ti) {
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
        int valueStart = config.getValueStart();
        int requiredLen = valueStart + 1;
        assertLength(msg, requiredLen, ti.name() + "长度不足,需要" + requiredLen + "字节");

        Object value;
        switch (ti) {
            case C_SC_NA_1:
                value = new SinglePointRemoteControl(msg[valueStart]);
                break;
            case C_DC_NA_1:
                value = new DoublePointRemoteControl(msg[valueStart]);
                break;
            case C_RC_NA_1:
                value = new RemoteDebug(msg[valueStart]);
                break;
            default:
                throw new ParserException("不支持的遥控类型: " + ti.name());
        }

        return Collections.singletonList(
            InfoElement.builder()
                .address(parseAddress(msg, infoStart, config.getIoaFieldLength()))
                .value(value)
                .build()
        );
    }

    @Override
    public byte[] encode(List<InfoElement> elements, ASDUFrame frame) throws ParserException {
        if (elements == null || elements.isEmpty()) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (InfoElement element : elements) {
            Object value = requireValue(element.getValue());
            int command;
            if (value instanceof SinglePointRemoteControl) {
                SinglePointRemoteControl sc = (SinglePointRemoteControl) value;
                command = (sc.isType() ? 0x80 : 0) | (sc.getStatu() & 0x01);
            } else if (value instanceof DoublePointRemoteControl) {
                DoublePointRemoteControl dc = (DoublePointRemoteControl) value;
                command = (dc.isType() ? 0x80 : 0) | (dc.getStatu() & 0x03);
            } else if (value instanceof RemoteDebug) {
                RemoteDebug rd = (RemoteDebug) value;
                command = (rd.isSe() ? 0x80 : 0) | (rd.getCommand() & 0x03);
            } else if (value instanceof Number) {
                command = ((Number) value).intValue() & 0xff;
            } else {
                throw new ParserException("不支持的遥控值类型: " + value.getClass().getName());
            }
            out.write(command);
        }
        return out.toByteArray();
    }
}

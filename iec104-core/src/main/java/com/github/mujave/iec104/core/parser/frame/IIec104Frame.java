package com.github.mujave.iec104.core.parser.frame;

import cn.hutool.core.util.StrUtil;
import com.github.mujave.iec104.core.constant.FrameType;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;

/**
 * I格式 帧
 *
 * @author 张雨
 * @date 2023/11/23 9:31
 */
public class IIec104Frame extends AIec104Frame {

    /**
     * 发送序列号
     */
    private short sendNo;
    /**
     * 接收序列号
     */
    private short receiveNo;

    private ASDUFrame asdu;

    /** 字段长度配置，编码时同步到 ASDU */
    private Iec104ProtocolConfig config = Iec104ProtocolConfig.DEFAULT;

    public Iec104ProtocolConfig getConfig() {
        return config;
    }

    public void setConfig(Iec104ProtocolConfig config) {
        this.config = config == null ? Iec104ProtocolConfig.DEFAULT : config;
    }

    public short getSendNo() {
        return sendNo;
    }

    public void setSendNo(short sendNo) {
        this.sendNo = sendNo;
    }

    public short getReceiveNo() {
        return receiveNo;
    }

    public void setReceiveNo(short receiveNo) {
        this.receiveNo = receiveNo;
    }

    public ASDUFrame getAsdu() {
        return asdu;
    }

    public void setAsdu(ASDUFrame asdu) {
        this.asdu = asdu;
    }

    public IIec104Frame() {
        this.setFrameType(FrameType.I);
    }

    @Override
    public String console() {
        return StrUtil.format("I帧 发送序列号:{}  接收序列号:{}\n---------------------------------------------\n{}",
                sendNo, receiveNo, asdu.console());
    }

    @Override
    public byte[] encode() {
        if (asdu != null && config != null) {
            asdu.setConfig(config);
        }
        byte[] asduBytes = asdu.encode();
        byte[] bytes = new byte[asduBytes.length + 6];
        bytes[0] = 0x68;
        bytes[1] = (byte) (asduBytes.length + 4);
        bytes[2] = (byte) ((sendNo & 0xFF) << 1);
        bytes[3] = (byte) ((sendNo >> 7) & 0xFF);
        bytes[4] = (byte) ((receiveNo & 0xFF) << 1);
        bytes[5] = (byte) ((receiveNo >> 7) & 0xFF);
        System.arraycopy(asduBytes, 0, bytes, 6, asduBytes.length);
        return bytes;
    }
}

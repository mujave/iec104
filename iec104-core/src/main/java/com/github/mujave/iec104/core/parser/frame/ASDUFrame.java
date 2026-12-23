package com.github.mujave.iec104.core.parser.frame;

import cn.hutool.core.util.StrUtil;

import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.codec.InfoElementCodecFactory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * @author 张雨
 * @date 2023/11/23 14:44
 */
@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@Slf4j
public class ASDUFrame implements Frame {

    /**
     * 类型标识符
     */
    private Ti ti;

    /**
     * 可变结构限定词 sq
     * true - sq=1 地址连续
     * false - sq=0 地址不连续
     */
    private boolean sq;

    /**
     * 可变结构限定词 信息元素个数
     */
    private short number;

    private boolean t;

    private boolean p_n;

    private Cot cot;

    private short address;

    private List<InfoElement> infoElements;

    private Short qos;

    /**
     * 传送原因第二字节：发起方地址（Originator Address），默认 0
     */
    private short originatorAddress;

    /** 字段长度配置，默认 CoT 2 / CA 2 / IOA 3 */
    @Builder.Default
    private Iec104ProtocolConfig config = Iec104ProtocolConfig.DEFAULT;

    /**
     * 组装控制台打印
     *
     * @return
     */
    @Override
    public String console() {
        String head = StrUtil.format(
                "  类型标识符:{}({})\n" + 
                "  可变结构限定词:[sq={},信息元素个数={}]\n" + 
                "  传输原因:[{}({}),T={},P/N={}]\n" +
                "  ASDU公共地址:{}\n" + 
                "---------------------------------------------\n",
                ti.getName(), ti.name(), sq ? "地址连续" : "地址不连续", number, cot.getName(), cot.name(), t ? "试验" : "未试验",
                p_n ? "否定确认" : "肯定确认", address);

        StringBuilder body = new StringBuilder();

        for (int i = 1; i <= infoElements.size(); i++) {
            body.append(StrUtil.format("※ 信息元素{} [{}]\n", i, infoElements.get(i - 1).console()));
        }
        if (qos != null) {
            body.append(StrUtil.format("  设定命令限定词QOS:{}\n", qos));
        }
        return head + body;
    }

    /**
     * 包装消息元素集
     *
     * @param msg 主站传过来的消息
     */
    public void wrapperInfo(byte[] msg) throws ParserException {
        wrapperInfo(msg, config == null ? Iec104ProtocolConfig.DEFAULT : config);
    }

    public void wrapperInfo(byte[] msg, Iec104ProtocolConfig protocolConfig) throws ParserException {
        if (ti == null) {
            throw new ParserException("类型标识符TI为空");
        }
        this.config = protocolConfig == null ? Iec104ProtocolConfig.DEFAULT : protocolConfig;
        if (msg == null || msg.length < this.config.getInfoStart()) {
            throw new ParserException("ASDU报文长度不足,至少需要" + this.config.getInfoStart() + "字节");
        }

        infoElements = InfoElementCodecFactory.getCodec(ti).decode(msg, this, this.config);
    }

    @Override
    public byte[] encode() {
        if (ti == null) {
            throw new IllegalStateException("类型标识符TI为空，无法编码ASDU");
        }
        if (cot == null) {
            throw new IllegalStateException("传送原因COT为空，无法编码ASDU");
        }
        int count = infoElements == null ? 0 : infoElements.size();
        if (count > 127) {
            throw new IllegalStateException("可变结构限定词最多支持127个信息元素，实际: " + count);
        }

        Iec104ProtocolConfig cfg = config == null ? Iec104ProtocolConfig.DEFAULT : config;
        int headerLen = 2 + cfg.getCotFieldLength() + cfg.getCommonAddressFieldLength();

        ByteArrayOutputStream infoBuf = new ByteArrayOutputStream();
        if (count > 0) {
            // SQ=1：首元素写一次 IOA，后续元素仅跟值；SQ=0：每个元素写 IOA + 值
            for (int i = 0; i < count; i++) {
                InfoElement element = infoElements.get(i);
                if (i == 0 || !sq) {
                    byte[] addr = element.getAddressByte(cfg.getIoaFieldLength());
                    infoBuf.write(addr, 0, addr.length);
                }
                try {
                    byte[] body = InfoElementCodecFactory.getCodec(ti)
                            .encode(java.util.Collections.singletonList(element), this, cfg);
                    infoBuf.write(body, 0, body.length);
                } catch (ParserException e) {
                    throw new IllegalStateException("编码信息元素失败: " + e.getMessage(), e);
                }
            }
        }

        byte[] bytes = new byte[headerLen + infoBuf.size() + (qos != null ? 1 : 0)];
        int pos = 0;
        bytes[pos++] = (byte) ti.getCode();
        // 可变结构限定词 sq + number
        bytes[pos++] = (byte) ((sq ? 0x80 : 0) + count);
        // 传送原因（第1字节 T/P/N/COT）
        bytes[pos++] = (byte) ((t ? 0x80 : 0) + (p_n ? 0x40 : 0) + (cot.getCode() & 0x3F));
        if (cfg.hasOriginatorAddress()) {
            bytes[pos++] = (byte) (originatorAddress & 0xFF);
        }
        // 公共地址（小端）
        for (int i = 0; i < cfg.getCommonAddressFieldLength(); i++) {
            bytes[pos++] = (byte) ((address >> (8 * i)) & 0xFF);
        }
        // 信息元素集
        byte[] info = infoBuf.toByteArray();
        System.arraycopy(info, 0, bytes, pos, info.length);
        pos += info.length;
        // QOS
        if (qos != null) {
            bytes[pos] = qos.byteValue();
        }
        return bytes;
    }
}

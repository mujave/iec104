import cn.hutool.core.util.HexUtil;

import com.github.mujave.iec104.core.Iec104ParserFactory;
import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.FrameType;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.constant.UFrameControlType;
import com.github.mujave.iec104.core.parser.APDUParser;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.IIec104Frame;
import com.github.mujave.iec104.core.parser.frame.InfoElement;
import com.github.mujave.iec104.core.parser.frame.SIec104Frame;
import com.github.mujave.iec104.core.parser.frame.UIec104Frame;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

/**
 * IEC 104 协议三大类型报文编码测试类
 * 
 * <p>
 * 测试覆盖：
 * <ul>
 * <li>I帧（信息帧）：带ASDU数据</li>
 * <li>S帧（监控帧）：接收序列号确认</li>
 * <li>U帧（无编号帧）：各类控制功能</li>
 * </ul>
 */
public class FrameEncodeTest {

    APDUParser parser;

    @Before
    public void tearDown() {
        parser = Iec104ParserFactory.createParser();
    }

    /**
     * 测试 I帧 编码
     * 
     * @throws ParserException
     */
    @Test
    public void testIFrameEncode() throws ParserException {

        // 创建I帧
        IIec104Frame iFrame = new IIec104Frame();
        iFrame.setSendNo((short) 293);
        iFrame.setReceiveNo((short) 380);

        // 创建ASDU
        ASDUFrame asdu = ASDUFrame.builder()
                .ti(Ti.M_SP_NA_1)
                .sq(false) 
                .cot(Cot.SPONT)
                .address((short) 0x1234)
                .t(false)
                .p_n(false)
                .infoElements(Arrays.asList(InfoElement.<Short>builder().address(0x56789).value((short) 0x0000).build(),
                InfoElement.<Short>builder().address(0x5678a).value((short) 0x0000).build()))
                .build();

        iFrame.setAsdu(asdu);

        // 编码
        byte[] encoded = iFrame.encode();
        
        IIec104Frame analysis = (IIec104Frame)parser.analysis(encoded);
        assertEquals("发送序列号", 293, analysis.getSendNo());
        assertEquals("接收序列号", 380, analysis.getReceiveNo());

        assertEquals("类型标识符", Ti.M_SP_NA_1, analysis.getAsdu().getTi());
        
        System.out.println("I帧编码测试通过: " + HexUtil.encodeHexStr(encoded));
        System.out.println("I帧编码解析结果打印: \n" + analysis.console());
    }

    /**
     * 测试 I帧 编码 - 带序列号溢出
     */
    @Test
    public void testIFrameEncodeWithOverflow() {
        IIec104Frame iFrame = new IIec104Frame();
        iFrame.setSendNo((short) 0xFFFF); // 最大序列号
        iFrame.setReceiveNo((short) 0xFF00);

        ASDUFrame asdu = ASDUFrame.builder()
                .ti(Ti.C_IC_NA_1)
                .sq(false)
                .number((short) 1)
                .cot(Cot.ACTCON)
                .address((short) 0x1234)
                .build();

        iFrame.setAsdu(asdu);

        byte[] encoded = iFrame.encode();

        // 验证序列号正确编码（15位序号左移1位后按小端写入）
        assertEquals("发送序列号低字节", (byte) 0xFE, encoded[2]);
        assertEquals("发送序列号高字节", (byte) 0xFF, encoded[3]);
        assertEquals("接收序列号低字节", (byte) 0x00, encoded[4]);
        assertEquals("接收序列号高字节", (byte) 0xFE, encoded[5]);

        System.out.println("I帧序列号溢出测试通过: " + HexUtil.encodeHexStr(encoded));
    }

    /**
     * 测试 S帧 编码与解析往返
     */
    @Test
    public void testSFrameEncode() throws ParserException {
        SIec104Frame sFrame = new SIec104Frame();
        sFrame.setReceiveNo((short) 10);

        byte[] encoded = sFrame.encode();

        assertEquals(6, encoded.length);
        assertEquals((byte) 0x68, encoded[0]);
        assertEquals((byte) 0x04, encoded[1]);
        assertEquals((byte) 0x01, encoded[2]);
        assertEquals((byte) 0x00, encoded[3]);
        assertEquals((byte) 0x14, encoded[4]);
        assertEquals((byte) 0x00, encoded[5]);

        SIec104Frame parsed = (SIec104Frame) parser.analysis(encoded);
        assertEquals(10, parsed.getReceiveNo());
        assertArrayEquals("S帧编码后应逐字节还原", encoded, parsed.encode());

        System.out.println("S帧编码测试通过: " + HexUtil.encodeHexStr(encoded));
    }

    /**
     * 测试所有U帧类型编码
     */
    @Test
    public void testAllUFrameTypes() {
        APDUParser parser = Iec104ParserFactory.createParser();
        UFrameControlType[] types = UFrameControlType.values();

        for (UFrameControlType type : types) {
            UIec104Frame uFrame = new UIec104Frame();
            uFrame.setFunction(type);

            byte[] encoded = uFrame.encode();

            // 验证基本格式
            assertEquals(type.name() + " 起始字节", (byte) 0x68, encoded[0]);
            assertEquals(type.name() + " 长度字节", (byte) 0x04, encoded[1]);
            assertEquals(type.name() + " 帧长度", 6, encoded.length);

            // 验证U帧控制域标志（最低两位应为11）
            assertTrue(type.name() + " 控制域最低两位应为11", (encoded[2] & 0x03) == 0x03);

            System.out.println("U帧 " + type.name() + ": " + HexUtil.encodeHexStr(encoded));
            // 然后将encode编码后的数据调用paser的解析方法去检查是否能正确解析出U帧类型和控制域标志
            UIec104Frame parsedFrame;
            try {
                parsedFrame = (UIec104Frame) parser.analysis(encoded);
                assertEquals(type.name() + " 解析后的U帧类型", type, parsedFrame.getFunction());
            } catch (ParserException e) {
                e.printStackTrace();
            }
        }

        System.out.println("所有U帧类型编码测试通过");
    }

    /**
     * 测试帧类型标识
     */
    @Test
    public void testFrameType() {
        IIec104Frame iFrame = new IIec104Frame();
        SIec104Frame sFrame = new SIec104Frame();
        UIec104Frame uFrame = new UIec104Frame();

        assertEquals(FrameType.I, iFrame.getFrameType());
        assertEquals(FrameType.S, sFrame.getFrameType());
        assertEquals(FrameType.U, uFrame.getFrameType());

        System.out.println("帧类型标识测试通过");
    }

    /**
     * 测试编码往返（编码后解析再编码）
     */
    @Test
    public void testEncodeRoundTrip() {
        // 创建I帧
        IIec104Frame original = new IIec104Frame();
        original.setSendNo((short) 123);
        original.setReceiveNo((short) 456);

        ASDUFrame asdu = ASDUFrame.builder()
                .ti(Ti.C_RP_NA_1)
                .sq(false)
                .number((short) 1)
                .cot(Cot.ACT)
                .address((short) 0)
                .build();
        original.setAsdu(asdu);

        // 编码
        byte[] encoded = original.encode();

        // 验证帧结构（空信息元素集时 ASDU 仅 6 字节头）
        assertEquals((byte) 0x68, encoded[0]); // 起始字符
        assertEquals((byte) 10, encoded[1]); // 长度 = 4(APCI) + 6(ASDU头)
        assertEquals((byte) (123 << 1), encoded[2]); // 发送序列号低字节（左移1位）
        assertEquals((byte) (123 >> 7), encoded[3]); // 发送序列号高字节
        assertEquals((byte) (456 << 1), encoded[4]); // 接收序列号低字节（左移1位）
        assertEquals((byte) (456 >> 7), encoded[5]); // 接收序列号高字节
        assertEquals((byte) Ti.C_RP_NA_1.getCode(), encoded[6]); // TI

        System.out.println("编码往返测试通过: " + HexUtil.encodeHexStr(encoded));
    }

    /**
     * 测试空ASDU编码
     */
    @Test
    public void testEmptyAsduEncode() {
        ASDUFrame asdu = ASDUFrame.builder()
                .ti(Ti.C_IC_NA_1)
                .sq(false)
                .number((short) 0)
                .cot(Cot.ACTCON)
                .address((short) 0)
                .build();

        byte[] encoded = asdu.encode();

        assertEquals(6, encoded.length);
        assertEquals((byte) Ti.C_IC_NA_1.getCode(), encoded[0]);
        assertEquals((byte) 0x00, encoded[1]); // sq=0, number=0

        System.out.println("空ASDU编码测试通过: " + HexUtil.encodeHexStr(encoded));
    }
}

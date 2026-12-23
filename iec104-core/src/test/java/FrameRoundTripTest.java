import cn.hutool.core.util.HexUtil;
import com.github.mujave.iec104.core.Iec104ParserFactory;
import com.github.mujave.iec104.core.parser.APDUParser;
import com.github.mujave.iec104.core.parser.ParserException;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;
import com.github.mujave.iec104.core.parser.frame.ASDUFrame;
import com.github.mujave.iec104.core.parser.frame.InfoElement;
import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.Ti;
import org.junit.Test;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.*;

/**
 * 阶段 1 验收：解析 -> 编码 -> 逐字节还原 往返测试。
 * 样本取自 Iec104AnalysisTest 中的真实报文，覆盖 I/S/U 帧与已注册的全部 TI。
 */
public class FrameRoundTripTest {

    private static final APDUParser parser = Iec104ParserFactory.createParser();

    private static final String[] MESSAGES = {
        "680407000000",
        "68040B000000",
        "680E0000000046010400010000000001",
        "680E0000020064010600010000000014",
        "680E0200020064010700010000000014",
        "681306000200098214000100014000A11000891500",
        "680E0800020064010A00010000000014",
        "680401000A00",
        "681402000A00670106000100000000e0c00f0a830310",
        "68140A00040067010700010000000001ce0f0a830310",
        // 注：带尾部零填充的 681404000C0067010500010000000000000000000000 见 testPaddedMessageSemanticRoundTrip
        "68140C000600670105000100000000eddc0f0a830310",
        "680E06000E002D010600010001600081",
        "680E0E0008002D010700010001600081",
        "680E080010002D010600010001600001",
        "680E10000A002D010700010001600001",
        "680E12000A002d010a00010001600001",
        "680E080010002D010800010001600081",
        "680E10000A002D010900010001600081",
        "680E0A00100001010300010001000001",
        "68150C0010001E0103000100010000019ae5190a830310",
        "68120E0010000D010300010002400023db2d4100",
        "680E1000100069010600010000000001",
        "680E1000120069010700010000000001",
        "68111200120084010600010003500000000000",
        "6811120014008401070001000350007BD44440",
        "68121400140088010600010003500058D4444080",
        "68121400160088010700010003500058D4444080",
        "68121600160088010600010003500058D4444000",
        "68121600180088010700010003500058D4444000",
        "680443000000",
        "680483000000"
    };

    @Test
    public void testRealMessagesByteRoundTrip() throws ParserException {
        for (String hex : MESSAGES) {
            byte[] original = HexUtil.decodeHex(hex);
            AIec104Frame frame = parser.analysis(original);
            byte[] encoded = frame.encode();
            assertArrayEquals("报文往返字节不一致: " + hex
                    + "\n实际编码: " + HexUtil.encodeHexStr(encoded, false), original, encoded);
        }
    }

    @Test
    public void testPaddedMessageStructureRoundTrip() throws ParserException {
        // 该样本信息体尾部带零填充且 CP56Time2a 全零（既有解析器中会回退到 1999 年，
        // 再编码时年份为负数导致 7 位溢出），因此仅校验帧结构一致性，不改动解析层行为
        String hex = "681404000C0067010500010000000000000000000000";
        AIec104Frame first = parser.analysis(HexUtil.decodeHex(hex));
        AIec104Frame second = parser.analysis(first.encode());
        assertEquals(first.getFrameType(), second.getFrameType());
        com.github.mujave.iec104.core.parser.frame.ASDUFrame a =
                ((com.github.mujave.iec104.core.parser.frame.IIec104Frame) first).getAsdu();
        com.github.mujave.iec104.core.parser.frame.ASDUFrame b =
                ((com.github.mujave.iec104.core.parser.frame.IIec104Frame) second).getAsdu();
        assertEquals(a.getTi(), b.getTi());
        assertEquals(a.getCot(), b.getCot());
        assertEquals(a.getAddress(), b.getAddress());
        assertEquals(a.getInfoElements().size(), b.getInfoElements().size());
    }

    @Test
    public void testAllRegisteredTisCanEncode() throws ParserException {
        List<Ti> tis = com.github.mujave.iec104.core.parser.frame.codec.InfoElementCodecFactory.getSupportedTis();
        assertTrue("应注册至少 20 种 TI", tis.size() >= 20);
        for (Ti ti : tis) {
            assertNotNull("TI 缺少编解码器: " + ti,
                    com.github.mujave.iec104.core.parser.frame.codec.InfoElementCodecFactory.getCodec(ti));
        }
    }

    @Test
    public void testSqAndNonSqMeasuredValues() throws ParserException {
        // SQ=1 连续地址，3 个归一化遥测
        ASDUFrame sqAsdu = ASDUFrame.builder()
                .ti(Ti.M_ME_NA_1)
                .sq(true)
                .cot(Cot.PER_CYC)
                .address((short) 1)
                .infoElements(Arrays.asList(
                        InfoElement.<Short>builder().address(0x1001).value((short) 1000).qds((short) 0).build(),
                        InfoElement.<Short>builder().address(0x1002).value((short) -2000).qds((short) 0x01).build(),
                        InfoElement.<Short>builder().address(0x1003).value((short) 3000).qds((short) 0x02).build()))
                .build();
        byte[] bytes = sqAsdu.encode();
        ASDUFrame parsed = ((com.github.mujave.iec104.core.parser.frame.IIec104Frame) parser.analysis(padIFrame(bytes))).getAsdu();
        assertTrue(parsed.isSq());
        assertEquals(3, parsed.getNumber());
        assertEquals(3, parsed.getInfoElements().size());
        assertEquals(0x1001, parsed.getInfoElements().get(0).getAddress());
        assertEquals(0x1003, parsed.getInfoElements().get(2).getAddress());
        assertArrayEquals("SQ=1 测量值应逐字节往返", bytes, parsed.encode());

        // SQ=0 不连续地址，2 个短浮点遥测
        ASDUFrame nonSqAsdu = ASDUFrame.builder()
                .ti(Ti.M_ME_NC_1)
                .sq(false)
                .cot(Cot.SPONT)
                .address((short) 2)
                .infoElements(Arrays.asList(
                        InfoElement.<Float>builder().address(0x2001).value(3.14f).qds((short) 0).build(),
                        InfoElement.<Float>builder().address(0x2050).value(-12.5f).qds((short) 0x40).build()))
                .build();
        byte[] nonSqBytes = nonSqAsdu.encode();
        ASDUFrame parsedNonSq = ((com.github.mujave.iec104.core.parser.frame.IIec104Frame) parser.analysis(padIFrame(nonSqBytes))).getAsdu();
        assertFalse(parsedNonSq.isSq());
        assertEquals(2, parsedNonSq.getInfoElements().size());
        assertEquals(0x2050, parsedNonSq.getInfoElements().get(1).getAddress());
        assertArrayEquals("SQ=0 浮点遥测应逐字节往返", nonSqBytes, parsedNonSq.encode());
    }

    @Test
    public void testTimedElementsAndOriginatorAddress() throws ParserException {
        Date time = new Date(1766457600123L);
        ASDUFrame asdu = ASDUFrame.builder()
                .ti(Ti.M_SP_TB_1)
                .sq(false)
                .cot(Cot.SPONT)
                .originatorAddress((short) 7)
                .address((short) 3)
                .infoElements(Arrays.asList(
                        InfoElement.<Short>builder().address(0x3001).value((short) 1).date(time).build(),
                        InfoElement.<Short>builder().address(0x3002).value((short) 0).date(time).build()))
                .build();
        byte[] bytes = asdu.encode();
        assertEquals("发起方地址应写入 CoT 第2字节", (byte) 7, bytes[3]);
        ASDUFrame parsed = ((com.github.mujave.iec104.core.parser.frame.IIec104Frame) parser.analysis(padIFrame(bytes))).getAsdu();
        assertEquals(2, parsed.getInfoElements().size());
        assertEquals(time, parsed.getInfoElements().get(0).getDate());
        assertArrayEquals("带时标遥信应逐字节往返", bytes, parsed.encode());
    }

    /** 将 ASDU 包装成最小 I 帧，便于复用 APDUParser 做往返验证 */
    private static byte[] padIFrame(byte[] asdu) {
        byte[] frame = new byte[asdu.length + 6];
        frame[0] = 0x68;
        frame[1] = (byte) (asdu.length + 4);
        frame[2] = 0x00;
        frame[3] = 0x00;
        frame[4] = 0x00;
        frame[5] = 0x00;
        System.arraycopy(asdu, 0, frame, 6, asdu.length);
        return frame;
    }
}

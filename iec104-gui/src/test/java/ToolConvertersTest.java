import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.DateUtil;
import com.github.mujave.iec104.core.parser.Iec104ProtocolConfig;
import com.github.mujave.iec104.core.parser.frame.AIec104Frame;
import com.github.mujave.iec104.gui.HexUtils;
import com.github.mujave.iec104.gui.ToolConverters;
import org.junit.Test;

import java.util.Date;

import static org.junit.Assert.*;

public class ToolConvertersTest {

    @Test
    public void testHexNormalizeAndFormat() {
        assertEquals("680400000000", HexUtils.normalize("0x68 04, 00-00_00\n00"));
        assertArrayEquals(new byte[]{0x68, 0x04, 0x00, 0x00, 0x00, 0x00},
                HexUtils.decode("68 04 00 00 00 00"));
        assertEquals("68 04 00 00 00 00", HexUtils.format(new byte[]{0x68, 0x04, 0, 0, 0, 0}));
        try {
            HexUtils.decode("68 4");
            fail("奇数长度应报错");
        } catch (IllegalArgumentException expected) {
        }
        try {
            HexUtils.decode("68 ZZ");
            fail("非法字符应报错");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void testParseFrameChineseConsole() throws Exception {
        AIec104Frame frame = ToolConverters.parseFrame(
                "68 0E 00 00 02 00 01 01 03 00 01 00 64 00 00 01",
                Iec104ProtocolConfig.DEFAULT);
        String console = frame.console();
        assertTrue(console.contains("I帧"));
        assertTrue(console.contains("单点信息"));
        assertTrue(console.contains("地址:100"));
    }

    @Test
    public void testParseFrameCompactConfig() throws Exception {
        Iec104ProtocolConfig cfg = new Iec104ProtocolConfig(1, 1, 2);
        AIec104Frame frame = ToolConverters.parseFrame("68 0B 00 00 02 00 01 01 03 01 64 00 01", cfg);
        assertTrue(frame.console().contains("值:1"));
    }

    @Test
    public void testTime2aRoundTrip() {
        Date date = DateUtil.parse("2026-12-23 11:30:00.123", DatePattern.NORM_DATETIME_MS_PATTERN);
        String hex = ToolConverters.dateToTime2aHex(date);
        assertEquals(14, hex.length());
        assertEquals("2026-12-23 11:30:00.123", ToolConverters.time2aHexToDate(hex));
    }

    @Test
    public void testFloatRoundTrip() {
        assertEquals("00 00 50 40", ToolConverters.floatToHex(3.25f));
        assertEquals(3.25f, ToolConverters.hexToFloat("00 00 50 40"), 0.0001f);
        assertEquals(-12.5f, ToolConverters.hexToFloat(ToolConverters.floatToHex(-12.5f)), 0.0001f);
    }

    @Test
    public void testRadixAndCalculate() {
        ToolConverters.RadixResult ff = ToolConverters.convertRadix("0xFF", 16);
        assertEquals(255, ff.signed);
        assertEquals("0x000000FF", ff.hex);
        assertEquals("11111111", ToolConverters.convertRadix("FF", 16).binary.split(" ")[3]);

        ToolConverters.RadixResult neg = ToolConverters.convertRadix("-1", 10);
        assertEquals(-1, neg.signed);
        assertEquals(4294967295L, neg.unsigned);
        assertEquals("0xFFFFFFFF", neg.hex);

        assertEquals(255, ToolConverters.calculate(0xFF, 0x0F, "|"));
        assertEquals(0x0F, ToolConverters.calculate(0xFF, 0x0F, "&"));
        assertEquals(0xF0, ToolConverters.calculate(0xFF, 0x0F, "^"));
        assertEquals(16, ToolConverters.calculate(1, 4, "<<"));
        assertEquals(7, ToolConverters.calculate(100, 13, "/"));
        try {
            ToolConverters.calculate(1, 0, "/");
            fail("除零应报错");
        } catch (IllegalArgumentException expected) {
        }
    }
}

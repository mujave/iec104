import cn.hutool.core.date.DatePattern;
import cn.hutool.core.util.HexUtil;
import com.github.mujave.iec104.core.parser.frame.Cp56Time2a;
import org.junit.Test;

import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

import static org.junit.Assert.*;

/**
 * Cp56Time2a 时间戳全面测试类
 * 
 * <p>测试覆盖：
 * <ul>
 *   <li>各种构造方式：时间戳、Date对象、字节数组、字符串</li>
 *   <li>编码为字节数组</li>
 *   <li>转换为十六进制字符串</li>
 *   <li>边界值测试</li>
 * </ul>
 */
public class Cp56Time2aComprehensiveTest {

    /**
     * 测试通过时间戳构造 Cp56Time2a
     */
    @Test
    public void testConstructorWithTimestamp() {
        // 使用固定时间戳避免测试不稳定
        long timestamp = 1457029558778L; // 2016-03-03 10:25:58.778 (UTC)
        
        Cp56Time2a time = Cp56Time2a.of(timestamp);
        
        // 验证基本字段（年份、时间部分，避免时区差异影响日期）
        assertEquals(2016, time.year());
        assertEquals(58, time.second());
        assertEquals(778, time.millisecond());
        
        // 验证十六进制输出
        String hexStr = time.toHexStr();
        assertNotNull(hexStr);
        assertEquals(14, hexStr.length());
        
        // 验证编码后解码能还原
        byte[] encoded = time.encode();
        Cp56Time2a decoded = Cp56Time2a.of(encoded);
        assertEquals(time.second(), decoded.second());
        assertEquals(time.millisecond(), decoded.millisecond());
        
        System.out.println("时间戳构造测试通过: " + hexStr);
    }

    /**
     * 测试通过 Date 对象构造 Cp56Time2a
     */
    @Test
    public void testConstructorWithDate() {
        Calendar cal = Calendar.getInstance();
        cal.set(2024, Calendar.JUNE, 15, 14, 30, 45);
        cal.set(Calendar.MILLISECOND, 500);
        
        Date date = cal.getTime();
        Cp56Time2a time = Cp56Time2a.of(date);
        
        assertEquals(2024, time.year());
        assertEquals(6, time.monthBaseOne());
        assertEquals(15, time.dayOfMonth());
        assertEquals(14, time.hour(true));
        assertEquals(30, time.minute());
        assertEquals(45, time.second());
        assertEquals(500, time.millisecond());
        
        // 验证编码的字节数组
        byte[] encoded = time.encode();
        assertNotNull(encoded);
        assertEquals(7, encoded.length);
        
        // 验证十六进制转换
        assertNotNull(time.toHexStr());
        
        System.out.println("Date对象构造测试通过: " + time.toHexStr());
    }

    /**
     * 测试通过字节数组构造 Cp56Time2a（解码）
     */
    @Test
    public void testConstructorWithBytes() {
        // 从报文中提取的时标数据: 9AE5190A830310
        byte[] timeBytes = HexUtil.decodeHex("9AE5190A830310");
        
        Cp56Time2a time = Cp56Time2a.of(timeBytes);
        
        // 验证解码后的时间字段
        assertEquals(2016, time.year());
        assertEquals(3, time.monthBaseOne());
        assertEquals(3, time.dayOfMonth());
        assertEquals(10, time.hour(true));
        assertEquals(25, time.minute());
        assertEquals(58, time.second());
        assertEquals(778, time.millisecond());
        
        // 验证编码后能还原
        byte[] encoded = time.encode();
        assertArrayEquals(timeBytes, encoded);
        
        System.out.println("字节数组构造测试通过: " + time.toHexStr());
    }

    /**
     * 测试通过字符串构造 Cp56Time2a
     */
    @Test
    public void testConstructorWithString() {
        String dateStr = "2024-01-15 10:30:45.500";
        
        Cp56Time2a time = Cp56Time2a.of(dateStr, DatePattern.NORM_DATETIME_MS_PATTERN);
        
        assertEquals(2024, time.year());
        assertEquals(1, time.monthBaseOne());
        assertEquals(15, time.dayOfMonth());
        assertEquals(10, time.hour(true));
        assertEquals(30, time.minute());
        assertEquals(45, time.second());
        assertEquals(500, time.millisecond());
        
        System.out.println("字符串构造测试通过: " + time.toHexStr());
    }

    /**
     * 测试编码为字节数组
     */
    @Test
    public void testEncode() {
        Calendar cal = Calendar.getInstance();
        cal.set(2024, Calendar.JANUARY, 1, 0, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        
        Cp56Time2a time = Cp56Time2a.of(cal.getTime());
        byte[] encoded = time.encode();
        
        // 验证字节数组长度
        assertEquals(7, encoded.length);
        
        // 验证年份 (2024 - 2000 = 24)
        assertEquals(24, encoded[6] & 0xFF);
        
        // 验证月份
        assertEquals(1, encoded[5] & 0xFF);
        
        // 验证分钟
        assertEquals(0, encoded[2] & 0xFF);
        
        // 验证小时
        assertEquals(0, encoded[3] & 0xFF);
        
        // 验证毫秒
        assertEquals(0, encoded[0] & 0xFF);
        assertEquals(0, encoded[1] & 0xFF);
        
        // 验证十六进制转换
        String hexStr = time.toHexStr();
        assertNotNull(hexStr);
        assertEquals(14, hexStr.length());
        
        System.out.println("编码测试通过: " + hexStr);
    }

    /**
     * 测试十六进制字符串输出
     */
    @Test
    public void testHexStringOutput() {
        int[] testCases = {0, 1, 999, 500, 123, 888};
        
        for (int ms : testCases) {
            Calendar cal = Calendar.getInstance();
            cal.set(2024, Calendar.JUNE, 15, 12, 30, 45);
            cal.set(Calendar.MILLISECOND, ms);
            
            Cp56Time2a time = Cp56Time2a.of(cal.getTime());
            String hexStr = time.toHexStr();
            
            // 验证十六进制字符串长度（7字节 * 2 = 14字符）
            assertEquals("十六进制字符串长度应为14", 14, hexStr.length());
        }
        
        System.out.println("十六进制输出测试通过");
    }

    /**
     * 测试边界值：毫秒字段溢出处理
     */
    @Test
    public void testMillisecondBoundary() {
        for (int ms : new int[]{0, 999}) {
            Calendar cal = Calendar.getInstance();
            cal.set(2024, Calendar.JANUARY, 1, 0, 0, 0);
            cal.set(Calendar.MILLISECOND, ms);
            
            Cp56Time2a time = Cp56Time2a.of(cal.getTime());
            byte[] encoded = time.encode();
            
            // 验证毫秒字段正确编码为2字节
            int decodedMs = ((encoded[1] & 0xff) << 8) + (encoded[0] & 0xff);
            assertEquals(ms, decodedMs);
        }
        
        System.out.println("毫秒边界测试通过");
    }

    /**
     * 测试边界值：日期字段（1-31号）
     */
    @Test
    public void testDayBoundary() {
        for (int day = 1; day <= 31; day++) {
            Calendar cal = Calendar.getInstance();
            cal.set(2024, Calendar.JANUARY, day, 0, 0, 0);
            cal.set(Calendar.MILLISECOND, 0);
            
            Cp56Time2a time = Cp56Time2a.of(cal.getTime());
            assertEquals(day, time.dayOfMonth());
            
            // 验证编码后解码能还原
            byte[] encoded = time.encode();
            Cp56Time2a decoded = Cp56Time2a.of(encoded);
            assertEquals(day, decoded.dayOfMonth());
        }
        
        System.out.println("日期边界测试通过");
    }

    /**
     * 测试边界值：小时字段（0-23）
     */
    @Test
    public void testHourBoundary() {
        for (int hour = 0; hour < 24; hour++) {
            Calendar cal = Calendar.getInstance();
            cal.set(2024, Calendar.JANUARY, 1, hour, 0, 0);
            cal.set(Calendar.MILLISECOND, 0);
            
            Cp56Time2a time = Cp56Time2a.of(cal.getTime());
            assertEquals(hour, time.hour(true));
        }
        
        System.out.println("小时边界测试通过");
    }

    /**
     * 测试星期编码（周日特殊处理）
     */
    @Test
    public void testDayOfWeekEncoding() {
        String[] dayNames = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        int[] dayOfWeeks = {Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
                           Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY};
        
        for (int i = 0; i < dayOfWeeks.length; i++) {
            Calendar cal = Calendar.getInstance();
            cal.set(2024, Calendar.JANUARY, 1, 0, 0, 0);
            cal.set(Calendar.DAY_OF_WEEK, dayOfWeeks[i]);
            
            Cp56Time2a time = Cp56Time2a.of(cal.getTime());
            byte[] encoded = time.encode();
            
            // 星期编码在字节4的高3位
            int weekInCode = (encoded[4] & 0xE0) >> 5;
            int expectedWeek = (dayOfWeeks[i] == Calendar.SUNDAY) ? 7 : (dayOfWeeks[i] - 1);
            
            assertEquals(dayNames[i] + " 星期编码错误", expectedWeek, weekInCode);
        }
        
        System.out.println("星期编码测试通过");
    }

    /**
     * 测试往返转换（编码->解码->编码）
     */
    @Test
    public void testRoundTrip() {
        // 使用测试报文中的时标数据
        byte[] originalBytes = HexUtil.decodeHex("9AE5190A830310");
        
        // 解码
        Cp56Time2a time = Cp56Time2a.of(originalBytes);
        
        // 再次编码
        byte[] encodedBytes = time.encode();
        
        // 验证往返一致
        assertArrayEquals("往返转换应保持数据不变", originalBytes, encodedBytes);
        
        // 验证十六进制字符串往返
        String hexStr = time.toHexStr();
        byte[] decodedFromHex = HexUtil.decodeHex(hexStr);
        assertArrayEquals("十六进制字符串往返应一致", originalBytes, decodedFromHex);
        
        System.out.println("往返转换测试通过");
    }

    /**
     * 测试控制台输出格式
     */
    @Test
    public void testConsoleOutput() {
        Calendar cal = Calendar.getInstance();
        cal.set(2024, Calendar.JUNE, 15, 14, 30, 45);
        cal.set(Calendar.MILLISECOND, 500);
        
        Cp56Time2a time = Cp56Time2a.of(cal.getTime());
        
        String consoleOutput = time.console();
        assertTrue("控制台输出应包含日期", consoleOutput.contains("2024-06-15"));
        assertTrue("控制台输出应包含时间", consoleOutput.contains("14:30:45"));
        assertTrue("控制台输出应包含毫秒", consoleOutput.contains("500"));
        
        System.out.println("控制台输出测试通过: " + consoleOutput);
    }
    
    /**
     * 测试带时区的构造
     */
    @Test
    public void testWithTimeZone() {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.set(2024, Calendar.JANUARY, 1, 0, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        
        Cp56Time2a utcTime = Cp56Time2a.of(cal.getTime());
        
        // 使用系统时区构造
        Calendar calLocal = Calendar.getInstance();
        calLocal.setTimeInMillis(cal.getTimeInMillis());
        Cp56Time2a localTime = Cp56Time2a.of(calLocal.getTime());
        
        // 验证两者编码相同（因为使用相同的时间戳）
        assertArrayEquals(utcTime.encode(), localTime.encode());
        
        System.out.println("时区测试通过");
    }

    /**
     * 测试各种构造方式的等价性
     */
    @Test
    public void testConstructorEquivalence() {
        Calendar cal = Calendar.getInstance();
        cal.set(2024, Calendar.MARCH, 15, 10, 30, 45);
        cal.set(Calendar.MILLISECOND, 500);
        
        // 使用不同方式构造
        Date date = cal.getTime();
        long timestamp = date.getTime();
        
        Cp56Time2a time1 = Cp56Time2a.of(timestamp);
        Cp56Time2a time2 = Cp56Time2a.of(date);
        
        // 验证编码结果相同
        assertArrayEquals("时间戳和Date构造应产生相同编码", time1.encode(), time2.encode());
        
        // 验证十六进制字符串相同
        assertEquals("十六进制字符串应相同", time1.toHexStr(), time2.toHexStr());
        
        System.out.println("构造方式等价性测试通过");
    }

    /**
     * 测试零值时间
     */
    @Test
    public void testZeroTime() {
        Calendar cal = Calendar.getInstance();
        cal.set(2000, Calendar.JANUARY, 1, 0, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        
        Cp56Time2a time = Cp56Time2a.of(cal.getTime());
        
        assertEquals(2000, time.year());
        assertEquals(1, time.monthBaseOne());
        assertEquals(1, time.dayOfMonth());
        assertEquals(0, time.hour(true));
        assertEquals(0, time.minute());
        assertEquals(0, time.second());
        assertEquals(0, time.millisecond());
        
        byte[] encoded = time.encode();
        assertEquals(0, encoded[6] & 0xFF);  // 年份 0
        assertEquals(1, encoded[5] & 0xFF);  // 月份 1
        
        System.out.println("零值时间测试通过");
    }
}

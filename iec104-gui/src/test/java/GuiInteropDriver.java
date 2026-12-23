import com.github.mujave.iec104.core.constant.Cot;
import com.github.mujave.iec104.core.constant.Ti;
import com.github.mujave.iec104.core.constant.UFrameControlType;
import com.github.mujave.iec104.core.link.LinkState;
import com.github.mujave.iec104.gui.Iec104ToolApp;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 互操作验证驱动：真实启动 Swing GUI，通过界面控件（选中/填值/点按钮）操作，
 * 再把工作台日志导出用于与 j60870 的报文比对。
 *
 * 用法: GuiInteropDriver <server|client> <host> <port> <logfile> [动作...]
 * 动作: sendU:TESTFR_C | sendI:C_IC_NA_1:value | sendRaw:680407000000 | wait:3000 | selectTI:C_IC_NA_1
 */
public class GuiInteropDriver {

    private static JFrame frame;
    private static JTextArea trafficArea;
    private static JComboBox<Ti> tiCombo;
    private static JComboBox<Cot> cotCombo;
    private static JTextField hostField;
    private static JTextField portField;
    private static JTextField ioaField;
    private static JTextField valueField;
    private static JTextField rawHexField;

    public static void main(String[] args) throws Exception {
        final String mode = args[0];
        final String host = args[1];
        final String port = args[2];
        final String logFile = args[3];
        List<String> actions = new ArrayList<>();
        for (int i = 4; i < args.length; i++) {
            actions.add(args[i]);
        }

        Iec104ToolApp.main(new String[0]);
        waitForFrame();
        resolveComponents();
        System.out.println("GUI_READY");

        SwingUtilities.invokeAndWait(() -> {
            JRadioButton radio = findRadio("server".equals(mode) ? "从站模式" : "主站模式", frame);
            radio.doClick();
            hostField.setText(host);
            portField.setText(port);
            findButton("启动监听 / 连接", frame).doClick();
        });
        System.out.println("GUI_START_CLICKED");

        // 等待启动完成
        waitUntil(() -> findLabelText(frame).contains("ACTIVE") || !findButton("启动监听 / 连接", frame).isEnabled(), 10000);
        System.out.println("GUI_STARTED " + findLabelText(frame));

        for (String action : actions) {
            String[] parts = action.split(":", 3);
            switch (parts[0]) {
                case "wait":
                    Thread.sleep(Long.parseLong(parts[1]));
                    break;
                case "sendU":
                    SwingUtilities.invokeAndWait(() -> findButton(parts[1], frame).doClick());
                    System.out.println("ACTION sendU:" + parts[1]);
                    break;
                case "sendRaw":
                    SwingUtilities.invokeAndWait(() -> {
                        rawHexField.setText(parts[1]);
                        findButton("发送", frame).doClick();
                    });
                    System.out.println("ACTION sendRaw:" + parts[1]);
                    break;
                case "selectTI":
                    SwingUtilities.invokeAndWait(() -> tiCombo.setSelectedItem(Ti.valueOf(parts[1])));
                    System.out.println("ACTION selectTI:" + parts[1]);
                    break;
                case "sendI":
                    String[] spec = parts[1].split("/");
                    final Ti ti = Ti.valueOf(spec[0]);
                    final Cot cot = spec.length > 1 ? Cot.valueOf(spec[1]) : null;
                    final String value = parts.length > 2 ? parts[2] : null;
                    SwingUtilities.invokeAndWait(() -> {
                        tiCombo.setSelectedItem(ti);
                        if (cot != null) {
                            cotCombo.setSelectedItem(cot);
                        }
                        if (value != null) {
                            valueField.setText(value);
                        }
                        findButton("发送 I 帧", frame).doClick();
                    });
                    System.out.println("ACTION sendI:" + action);
                    break;
                default:
                    System.out.println("UNKNOWN_ACTION " + action);
            }
        }

        Thread.sleep(1500);
        final AtomicReference<String> dump = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> dump.set(trafficArea.getText()));
        Files.write(new File(logFile).toPath(), dump.get().getBytes(StandardCharsets.UTF_8));
        System.out.println("DUMP_LINES " + dump.get().split("\n").length);
        System.out.println("STATE " + findLabelText(frame));
        System.out.println("GUI_DONE");
        System.exit(0);
    }

    private static void waitForFrame() throws Exception {
        waitUntil(() -> {
            for (Frame f : Frame.getFrames()) {
                if (f instanceof JFrame && f.isVisible()) {
                    return true;
                }
            }
            return false;
        }, 10000);
        SwingUtilities.invokeAndWait(() -> {
            for (Frame f : Frame.getFrames()) {
                if (f instanceof JFrame && f.isVisible()) {
                    frame = (JFrame) f;
                    break;
                }
            }
        });
    }

    private static void resolveComponents() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<JTextArea> areas = new ArrayList<>();
            List<JTextField> fields = new ArrayList<>();
            List<JComboBox> combos = new ArrayList<>();
            collect(frame, JTextArea.class, areas);
            collect(frame, JTextField.class, fields);
            collect(frame, JComboBox.class, combos);
            for (JTextArea a : areas) {
                if (a.getColumns() == 62) {
                    trafficArea = a;
                }
            }
            for (JComboBox<?> c : combos) {
                Object sel = c.getSelectedItem();
                if (sel instanceof Ti) {
                    tiCombo = (JComboBox<Ti>) c;
                } else if (sel instanceof Cot) {
                    cotCombo = (JComboBox<Cot>) c;
                }
            }
            // 工作台参数行里的文本框：按文本初值区分
            for (JTextField f : fields) {
                String t = f.getText();
                if ("0.0.0.0".equals(t) || "127.0.0.1".equals(t)) {
                    hostField = f;
                } else if ("2404".equals(t)) {
                    portField = f;
                } else if ("100".equals(t)) {
                    ioaField = f;
                } else if (f.getColumns() == 30) {
                    rawHexField = f;
                }
            }
            // 值输入框：与应用 TI 默认值后位于 iBox 第 4 行
            for (JTextField f : fields) {
                if (f.getColumns() == 10) {
                    valueField = f;
                }
            }
        });
        if (trafficArea == null || tiCombo == null || cotCombo == null
                || hostField == null || portField == null || valueField == null || rawHexField == null) {
            throw new IllegalStateException("组件定位失败: traffic=" + trafficArea + " ti=" + tiCombo
                    + " cot=" + cotCombo + " host=" + hostField + " port=" + portField
                    + " value=" + valueField + " raw=" + rawHexField);
        }
        System.out.println("COMPONENTS_OK");
    }

    @SuppressWarnings("unchecked")
    private static <T extends Component> void collect(Container root, Class<T> type, List<T> out) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) {
                out.add((T) c);
            }
            if (c instanceof Container) {
                collect((Container) c, type, out);
            }
        }
    }

    private static JRadioButton findRadio(String text, Container root) {
        List<JRadioButton> list = new ArrayList<>();
        collect(root, JRadioButton.class, list);
        for (JRadioButton b : list) {
            if (b.getText() != null && b.getText().contains(text)) {
                return b;
            }
        }
        throw new IllegalStateException("找不到单选按钮: " + text);
    }

    private static JButton findButton(String text, Container root) {
        List<JButton> list = new ArrayList<>();
        collect(root, JButton.class, list);
        for (JButton b : list) {
            if (text.equals(b.getText())) {
                return b;
            }
        }
        throw new IllegalStateException("找不到按钮: " + text);
    }

    private static String findLabelText(Container root) {
        List<JLabel> list = new ArrayList<>();
        collect(root, JLabel.class, list);
        for (JLabel l : list) {
            if (l.getText() != null && l.getText().startsWith("链路状态")) {
                return l.getText();
            }
        }
        return "";
    }

    private static void waitUntil(java.util.concurrent.Callable<Boolean> cond, long timeoutMs) throws Exception {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            final AtomicReference<Boolean> ok = new AtomicReference<>(false);
            SwingUtilities.invokeAndWait(() -> {
                try {
                    ok.set(cond.call());
                } catch (Exception e) {
                    ok.set(false);
                }
            });
            if (ok.get()) {
                return;
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("等待超时: " + timeoutMs + "ms");
    }
}

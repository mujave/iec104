import com.github.mujave.iec104.gui.Iec104ToolApp;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 用离屏绘制抓取各页签界面，验证布局调整效果 */
public class GuiScreenshot {

    public static void main(String[] args) throws Exception {
        String dir = args[0];
        Iec104ToolApp.main(new String[0]);
        Thread.sleep(1500);
        JFrame frame = null;
        for (Frame f : Frame.getFrames()) {
            if (f instanceof JFrame && f.isVisible()) {
                frame = (JFrame) f;
            }
        }
        if (frame == null) {
            throw new IllegalStateException("未找到 GUI 窗口");
        }
        final JFrame f = frame;
        List<JTabbedPane> panes = new ArrayList<>();
        collectPane(f, panes);
        final JTabbedPane tabs = panes.get(0);

        for (int i = 0; i < tabs.getTabCount(); i++) {
            final int idx = i;
            SwingUtilities.invokeAndWait(() -> tabs.setSelectedIndex(idx));
            Thread.sleep(300);
            if (idx == 1) {
                SwingUtilities.invokeAndWait(() -> {
                    findButton("填入示例", f).doClick();
                    findButton("解析报文", f).doClick();
                });
                Thread.sleep(200);
            }
            if (idx == 4) {
                SwingUtilities.invokeAndWait(() -> findButton("转换", f).doClick());
                Thread.sleep(200);
            }
            final File out = new File(dir, "tab" + idx + ".png");
            SwingUtilities.invokeAndWait(() -> {
                BufferedImage img = new BufferedImage(f.getWidth(), f.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                f.paintAll(g);
                g.dispose();
                try {
                    ImageIO.write(img, "png", out);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            System.out.println("SHOT " + out.getAbsolutePath() + " " + tabs.getTitleAt(idx));
        }
        System.exit(0);
    }

    private static void collectPane(Container c, List<JTabbedPane> out) {
        for (Component comp : c.getComponents()) {
            if (comp instanceof JTabbedPane) {
                out.add((JTabbedPane) comp);
            }
            if (comp instanceof Container) {
                collectPane((Container) comp, out);
            }
        }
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

    @SuppressWarnings("unchecked")
    private static <T extends Component> void collect(Container c, Class<T> type, List<T> out) {
        for (Component comp : c.getComponents()) {
            if (type.isInstance(comp)) {
                out.add((T) comp);
            }
            if (comp instanceof Container) {
                collect((Container) comp, type, out);
            }
        }
    }
}

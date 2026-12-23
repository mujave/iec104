package com.github.mujave.iec104.gui;

import javax.swing.*;
import java.awt.*;

/**
 * IEC 104 联调与协议工具箱（Swing GUI）。
 * <p>
 * 提供：主站/从站联调工作台、单条报文解析、CP56Time2a 时标转换、
 * IEEE754 短浮点转换、进制计算器。
 */
public class Iec104ToolApp {

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // 使用默认 CrossPlatform L&F
        }
        SwingUtilities.invokeLater(Iec104ToolApp::createAndShow);
    }

    private static void createAndShow() {
        JFrame frame = new JFrame("IEC 104 联调与协议工具箱  v4.0");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                int choice = JOptionPane.showConfirmDialog(frame,
                        "确定退出 IEC 104 工具箱吗？", "退出确认",
                        JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (choice == JOptionPane.YES_OPTION) {
                    frame.dispose();
                    System.exit(0);
                }
            }
        });

        JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP);
        tabs.addTab("联调工作台", new LinkWorkbenchPanel());
        tabs.addTab("单条报文解析", new FrameParserPanel());
        tabs.addTab("时标转换", new TimeConverterPanel());
        tabs.addTab("短浮点转换", new FloatConverterPanel());
        tabs.addTab("进制计算器", new RadixCalculatorPanel());

        frame.setJMenuBar(buildMenuBar(tabs));
        frame.add(tabs, BorderLayout.CENTER);

        JLabel status = new JLabel("  IEC 60870-5-104 / DL/T634.5104-2009  |  支持 CoT/CA/IOA 字段长度可配置");
        frame.add(status, BorderLayout.SOUTH);

        frame.setSize(1180, 760);
        frame.setMinimumSize(new Dimension(980, 620));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private static JMenuBar buildMenuBar(final JTabbedPane tabs) {
        JMenuBar bar = new JMenuBar();
        JMenu view = new JMenu("视图");
        for (int i = 0; i < tabs.getTabCount(); i++) {
            final int index = i;
            JMenuItem item = new JMenuItem(tabs.getTitleAt(i));
            item.addActionListener(e -> tabs.setSelectedIndex(index));
            view.add(item);
        }
        view.addSeparator();
        JMenuItem exit = new JMenuItem("退出");
        exit.addActionListener(e -> System.exit(0));
        view.add(exit);
        bar.add(view);

        JMenu help = new JMenu("帮助");
        JMenuItem about = new JMenuItem("关于");
        about.addActionListener(e -> JOptionPane.showMessageDialog(null,
                "IEC 104 联调与协议工具箱\n"
                        + "基于 iec104-core 4.0.0（Apache-2.0）\n\n"
                        + "• 从站模式：作为 TCP Server 等待主站连接，自动完成 STARTDT 握手\n"
                        + "• 主站模式：作为 TCP Client 主动连接，自动发送 STARTDT_C\n"
                        + "• 链路状态机维护 V(S)/V(R)、k/w 窗口与 t1/t2/t3 定时器\n"
                        + "• 字段长度 CoT / CA / IOA 可在页面自由配置",
                "关于", JOptionPane.INFORMATION_MESSAGE));
        help.add(about);
        bar.add(help);
        return bar;
    }
}

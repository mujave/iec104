package com.github.mujave.iec104.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;

/**
 * 进制计算器：2/8/10/16 进制互转 + 32 位常用运算 + 字节位视图。
 */
public class RadixCalculatorPanel extends JPanel {

    private static final String[] RADIX_NAMES = {"十进制", "十六进制", "二进制", "八进制"};
    private static final int[] RADIX_VALUES = {10, 16, 2, 8};

    private final JTextField fieldA = new JTextField("100", 22);
    private final JTextField fieldB = new JTextField("", 22);
    private final JComboBox<String> radixA = new JComboBox<>(RADIX_NAMES);
    private final JComboBox<String> radixB = new JComboBox<>(RADIX_NAMES);
    private final JComboBox<String> operator = new JComboBox<>(new String[]{"+", "-", "*", "/", "&", "|", "^", "<<", ">>", "无(仅转换)"});
    private final JTextArea resultArea = new JTextArea(10, 60);

    private final JTextField convertField = new JTextField("68", 20);
    private final JComboBox<String> convertRadix = new JComboBox<>(RADIX_NAMES);
    private final JTextArea convertResult = new JTextArea(4, 60);

    public RadixCalculatorPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel inputPanel = new JPanel(new GridLayout(2, 1, 0, 8));
        inputPanel.setBorder(BorderFactory.createTitledBorder("输入（按 32 位整数处理）"));

        JPanel rowA = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        rowA.add(new JLabel("操作数 A:"));
        fieldA.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        rowA.add(fieldA);
        rowA.add(radixA);
        inputPanel.add(rowA);

        JPanel rowB = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        rowB.add(new JLabel("操作数 B:"));
        fieldB.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        rowB.add(fieldB);
        rowB.add(radixB);
        inputPanel.add(rowB);
        add(inputPanel, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(8, 8));
        JPanel opBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        opBar.add(new JLabel("运算:"));
        opBar.add(operator);
        center.add(opBar, BorderLayout.NORTH);
        resultArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        resultArea.setEditable(false);
        resultArea.setBackground(new Color(250, 250, 250));
        center.add(new JScrollPane(resultArea), BorderLayout.CENTER);
        center.add(buildConvertPanel(), BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        JButton calcBtn = new JButton("计算");
        JButton swapBtn = new JButton("交换 A/B");
        JButton clearBtn = new JButton("清空");
        actions.add(swapBtn);
        actions.add(clearBtn);
        actions.add(calcBtn);
        add(actions, BorderLayout.SOUTH);

        calcBtn.addActionListener((ActionEvent e) -> calculate());
        swapBtn.addActionListener((ActionEvent e) -> {
            String tmp = fieldA.getText();
            fieldA.setText(fieldB.getText());
            fieldB.setText(tmp);
            int idx = radixA.getSelectedIndex();
            radixA.setSelectedIndex(radixB.getSelectedIndex());
            radixB.setSelectedIndex(idx);
        });
        clearBtn.addActionListener((ActionEvent e) -> {
            fieldA.setText("");
            fieldB.setText("");
            resultArea.setText("");
            convertField.setText("");
            convertResult.setText("");
        });
    }

    /** 独立的进制转换区：输入一个值 + 源进制，直接给出全部进制视图 */
    private JPanel buildConvertPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.setBorder(BorderFactory.createTitledBorder("独立进制转换（不参与运算）"));

        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row.add(new JLabel("输入值:"));
        convertField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        row.add(convertField);
        row.add(new JLabel("源进制:"));
        row.add(convertRadix);
        JButton convertBtn = new JButton("转换");
        row.add(convertBtn);
        panel.add(row, BorderLayout.NORTH);

        convertResult.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        convertResult.setEditable(false);
        convertResult.setBackground(new Color(250, 250, 250));
        panel.add(new JScrollPane(convertResult), BorderLayout.CENTER);

        convertBtn.addActionListener((ActionEvent e) -> {
            try {
                int from = RADIX_VALUES[convertRadix.getSelectedIndex()];
                ToolConverters.RadixResult r = ToolConverters.convertRadix(convertField.getText(), from);
                convertResult.setForeground(Color.BLACK);
                convertResult.setText("十进制:   " + r.decimal + "  (无符号 " + r.unsignedDecimal + ")"
                        + "\n十六进制: " + r.hex
                        + "\n八进制:   " + r.octal
                        + "\n二进制:   " + r.binary);
            } catch (Exception ex) {
                convertResult.setForeground(new Color(180, 30, 30));
                convertResult.setText("转换失败: " + ex.getMessage());
            }
        });
        return panel;
    }

    private void calculate() {
        try {
            ToolConverters.RadixResult a = ToolConverters.convertRadix(
                    fieldA.getText(), RADIX_VALUES[radixA.getSelectedIndex()]);
            String op = (String) operator.getSelectedItem();
            int result = a.signed;
            String expression = a.decimal;
            if (!"无(仅转换)".equals(op)) {
                if (fieldB.getText().trim().isEmpty()) {
                    throw new IllegalArgumentException("请输入操作数 B，或选择「无(仅转换)」");
                }
                ToolConverters.RadixResult b = ToolConverters.convertRadix(
                        fieldB.getText(), RADIX_VALUES[radixB.getSelectedIndex()]);
                expression = a.decimal + " " + op + " " + b.decimal;
                result = ToolConverters.calculate(a.signed, b.signed, op);
            }
            ToolConverters.RadixResult r = new ToolConverters.RadixResult(result);
            resultArea.setForeground(Color.BLACK);
            resultArea.setText("表达式:       " + expression
                    + "\n有符号十进制: " + r.decimal
                    + "\n无符号十进制: " + r.unsignedDecimal
                    + "\n十六进制:     " + r.hex
                    + "\n八进制:       " + r.octal
                    + "\n二进制:       " + r.binary
                    + "\n\n32 位字节位视图（按高字节到低字节）:\n" + r.byteBitView);
        } catch (Exception ex) {
            resultArea.setForeground(new Color(180, 30, 30));
            resultArea.setText("计算失败: " + ex.getMessage());
        }
    }
}

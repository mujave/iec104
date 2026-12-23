package com.github.mujave.iec104.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;

/**
 * IEEE754 短浮点（4 字节小端）转换页。
 */
public class FloatConverterPanel extends JPanel {

    private final JTextField floatField = new JTextField("3.25", 24);
    private final JTextField hexField = new JTextField(24);
    private final JTextArea resultArea = new JTextArea(10, 60);

    public FloatConverterPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel top = new JPanel(new GridLayout(2, 1, 0, 8));
        top.setBorder(BorderFactory.createTitledBorder("IEEE754 单精度浮点 <-> 4 字节小端 Hex"));

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        row1.add(new JLabel("十进制浮点 →"));
        row1.add(floatField);
        JButton floatToHex = new JButton("转 4 字节 Hex");
        row1.add(floatToHex);
        top.add(row1);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        row2.add(new JLabel("小端 Hex →   "));
        hexField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        row2.add(hexField);
        JButton hexToFloat = new JButton("转十进制浮点");
        row2.add(hexToFloat);
        top.add(row2);
        add(top, BorderLayout.NORTH);

        resultArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        resultArea.setEditable(false);
        resultArea.setBackground(new Color(250, 250, 250));
        add(new JScrollPane(resultArea), BorderLayout.CENTER);

        floatToHex.addActionListener((ActionEvent e) -> {
            try {
                float value = Float.parseFloat(floatField.getText().trim());
                String hex = ToolConverters.floatToHex(value);
                hexField.setText(hex);
                int bits = Float.floatToRawIntBits(value);
                resultArea.setForeground(Color.BLACK);
                resultArea.setText("十进制:     " + value
                        + "\n小端 Hex:   " + hex
                        + "\nIEEE754 位: " + bitsToBinary(bits)
                        + "\n  符号位: " + ((bits >> 31) & 1)
                        + "   指数(8位): " + ((bits >> 23) & 0xff)
                        + "   尾数(23位): " + (bits & 0x7fffff)
                        + "\n\nIEC 104 中 M_ME_NC_1 / M_ME_TF_1 采用 4 字节小端短浮点，后跟 1 字节品质描述词。");
            } catch (Exception ex) {
                showError(ex.getMessage());
            }
        });

        hexToFloat.addActionListener((ActionEvent e) -> {
            try {
                float value = ToolConverters.hexToFloat(hexField.getText());
                floatField.setText(String.valueOf(value));
                int bits = Float.floatToRawIntBits(value);
                resultArea.setForeground(Color.BLACK);
                resultArea.setText("小端 Hex:   " + HexUtils.format(HexUtils.decode(hexField.getText()))
                        + "\n十进制:     " + value
                        + "\nIEEE754 位: " + bitsToBinary(bits)
                        + "\n  符号位: " + ((bits >> 31) & 1)
                        + "   指数(8位): " + ((bits >> 23) & 0xff)
                        + "   尾数(23位): " + (bits & 0x7fffff));
            } catch (Exception ex) {
                showError(ex.getMessage());
            }
        });
    }

    private static String bitsToBinary(int bits) {
        String s = Integer.toBinaryString(bits);
        while (s.length() < 32) {
            s = "0" + s;
        }
        return s.substring(0, 1) + " " + s.substring(1, 9) + " " + s.substring(9, 32);
    }

    private void showError(String message) {
        resultArea.setForeground(new Color(180, 30, 30));
        resultArea.setText("转换失败: " + message);
    }
}

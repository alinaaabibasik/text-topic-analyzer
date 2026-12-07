package ru.bonch.textanalyzer;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.plaf.basic.BasicButtonUI;

/** Цвета и шрифты графического интерфейса. */
final class InterfaceStyle {
    static final Color GREEN = new Color(224, 246, 209);
    static final Color INK = new Color(48, 77, 52);
    private static final Color YELLOW = new Color(255, 239, 129);
    private static final Color PAPER = new Color(255, 255, 247);

    /** Класс содержит только статические методы. */
    private InterfaceStyle() {
    }

    /** Возвращает единый системный шрифт с поддержкой кириллицы. */
    static Font font(int style, int size) {
        return new Font(Font.SANS_SERIF, style, size);
    }

    /** Применяет оформление к компоненту и вложенным элементам. */
    static void apply(Component component) {
        Font current = component.getFont();
        component.setFont(font(current == null ? Font.PLAIN : current.getStyle(),
                current == null ? 13 : current.getSize()));
        component.setForeground(INK);
        if (component instanceof JPanel || component instanceof JCheckBox
                || component instanceof JTabbedPane) {
            component.setBackground(GREEN);
        }
        if (component instanceof JButton button) {
            styleButton(button);
        } else if (component instanceof JTextArea || component instanceof JTextField) {
            component.setBackground(PAPER);
        }
        if (component instanceof Container container && !(component instanceof JComboBox<?>)) {
            for (Component child : container.getComponents()) {
                apply(child);
            }
        }
    }

    /** Настраивает обычную кнопку Swing без рисованного декора. */
    private static void styleButton(JButton button) {
        button.setUI(new BasicButtonUI());
        button.setBackground(YELLOW);
        button.setForeground(INK);
        button.setFont(font(Font.BOLD, 13));
        button.setOpaque(true);
        button.setContentAreaFilled(true);
    }
}

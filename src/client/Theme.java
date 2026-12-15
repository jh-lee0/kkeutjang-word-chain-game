package client;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.Border;

/**
 * 모든 화면이 같이 쓰는 색과 글꼴, 컴포넌트 스타일.
 * 게임 테마가 정해지면 이 파일만 바꿔서 전체 화면에 적용한다.
 */
public final class Theme {
    // 색상
    public static final Color BACKGROUND = new Color(245, 246, 250);
    public static final Color SURFACE = Color.WHITE;
    public static final Color PRIMARY = new Color(66, 99, 235);
    public static final Color PRIMARY_DARK = new Color(48, 74, 190);
    public static final Color ACCENT = new Color(255, 170, 0);
    public static final Color ACCENT_LIGHT = new Color(255, 246, 214);
    public static final Color DANGER = new Color(229, 72, 77);
    public static final Color SUCCESS = new Color(46, 160, 67);
    public static final Color TEXT = new Color(33, 37, 41);
    public static final Color TEXT_MUTED = new Color(120, 126, 135);
    public static final Color BORDER = new Color(222, 226, 230);
    public static final Color DISABLED = new Color(235, 236, 240);
    public static final Color DISABLED_BUTTON = new Color(200, 204, 210);

    // 글꼴
    private static final String FONT_NAME = "맑은 고딕";
    public static final Font TITLE = new Font(FONT_NAME, Font.BOLD, 26);
    public static final Font HEADING = new Font(FONT_NAME, Font.BOLD, 16);
    public static final Font BODY = new Font(FONT_NAME, Font.PLAIN, 13);
    public static final Font BODY_BOLD = new Font(FONT_NAME, Font.BOLD, 13);
    public static final Font WORD = new Font(FONT_NAME, Font.BOLD, 30);

    private Theme() {}

    public static JButton button(String text, Color color) {
        JButton b = new JButton(text);
        b.setFont(BODY_BOLD);
        b.setForeground(Color.WHITE);
        b.setBackground(color);
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setOpaque(true);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        // 비활성화되면 회색으로 바꿔, 누를 수 없는 버튼이 눌러질 것처럼 보이지 않게 한다
        b.addPropertyChangeListener("enabled", e -> b.setBackground(b.isEnabled() ? color : DISABLED_BUTTON));
        return b;
    }

    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    public static JTextField textField() {
        JTextField f = new JTextField();
        f.setFont(BODY);
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(2, 8, 2, 8)));
        return f;
    }

    // 흰 바탕에 얇은 테두리를 두른 카드 패널
    public static JPanel card() {
        JPanel p = new JPanel();
        p.setBackground(SURFACE);
        p.setBorder(cardBorder(BORDER, 1));
        return p;
    }

    public static Border cardBorder(Color color, int thickness) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(color, thickness), BorderFactory.createEmptyBorder(10, 12, 10, 12));
    }

    public static void padding(JComponent c, int size) {
        c.setBorder(BorderFactory.createEmptyBorder(size, size, size, size));
    }
}

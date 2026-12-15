package client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * 모든 화면이 같이 쓰는 색, 글꼴, 컴포넌트 스타일.
 * 테마: 폭탄 돌리기 (밝은 만화풍). 하늘색 배경에 흰 카드, 불꽃 주황을 강조색으로 쓴다.
 */
public final class Theme {
    // 색상
    public static final Color BACKGROUND = new Color(196, 228, 255);   // 하늘색
    public static final Color BACKGROUND_2 = new Color(255, 232, 214); // 배경 그라데이션 아래쪽 (복숭아색)
    public static final Color SURFACE = Color.WHITE;                   // 카드 바탕
    public static final Color SURFACE_LIGHT = new Color(242, 245, 250); // 입력칸, 표 줄
    public static final Color PRIMARY = new Color(255, 112, 20);       // 불꽃 주황
    public static final Color PRIMARY_DARK = new Color(226, 88, 0);
    public static final Color ACCENT = new Color(245, 166, 0);         // 심지 불꽃 노랑
    public static final Color DANGER = new Color(240, 68, 82);
    public static final Color SUCCESS = new Color(32, 184, 110);
    public static final Color INFO = new Color(59, 130, 246);
    public static final Color TEXT = new Color(43, 45, 66);
    public static final Color TEXT_MUTED = new Color(122, 129, 148);
    public static final Color BORDER = new Color(214, 220, 232);
    public static final Color DISABLED_BUTTON = new Color(200, 205, 216);
    public static final Color NEUTRAL = new Color(122, 136, 166);      // 보조 버튼 (새로고침, 취소 등)

    // 참가자 자리마다 쓰는 색 (0번 자리부터)
    public static final Color[] SEAT_COLORS = {
            new Color(255, 140, 60), new Color(80, 150, 255), new Color(46, 196, 130), new Color(236, 100, 190)
    };

    // 글꼴
    private static final String FONT_NAME = "맑은 고딕";
    public static final Font LOGO = new Font(FONT_NAME, Font.BOLD, 46);
    public static final Font TITLE = new Font(FONT_NAME, Font.BOLD, 26);
    public static final Font HEADING = new Font(FONT_NAME, Font.BOLD, 16);
    public static final Font BODY = new Font(FONT_NAME, Font.PLAIN, 13);
    public static final Font BODY_BOLD = new Font(FONT_NAME, Font.BOLD, 13);
    public static final Font SMALL = new Font(FONT_NAME, Font.BOLD, 11);
    public static final Font WORD = new Font(FONT_NAME, Font.BOLD, 34);

    private Theme() {}

    // ===== 컴포넌트 만들기 =====

    public static RoundButton button(String text, Color color) {
        return new RoundButton(text, color);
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
        f.setBackground(SURFACE_LIGHT);
        f.setForeground(TEXT);
        f.setCaretColor(ACCENT);
        f.setDisabledTextColor(TEXT_MUTED);
        f.setSelectionColor(PRIMARY_DARK);
        f.setSelectedTextColor(Color.WHITE);
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(2, 10, 2, 10)));
        return f;
    }

    public static <T> JComboBox<T> comboBox(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        cb.setFont(BODY);
        cb.setBackground(SURFACE_LIGHT);
        cb.setForeground(TEXT);
        cb.setBorder(BorderFactory.createLineBorder(BORDER));
        // 오른쪽 화살표 버튼을 어두운 바탕에 노란 삼각형으로 직접 그린다
        cb.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton arrow = new JButton() {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = smooth(g);
                        g2.setColor(SURFACE_LIGHT);
                        g2.fillRect(0, 0, getWidth(), getHeight());
                        int cx = getWidth() / 2, cy = getHeight() / 2;
                        g2.setColor(ACCENT);
                        g2.fillPolygon(new int[]{cx - 5, cx + 5, cx}, new int[]{cy - 2, cy - 2, cy + 4}, 3);
                        g2.dispose();
                    }
                };
                arrow.setBorder(BorderFactory.createEmptyBorder());
                arrow.setFocusPainted(false);
                return arrow;
            }

            // 닫혀 있을 때 보이는 선택값: 기본 그리기 대신 어두운 바탕에 흰 글씨로 직접 그린다
            @Override
            public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
                g.setColor(SURFACE_LIGHT);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            @Override
            public void paintCurrentValue(Graphics g, Rectangle bounds, boolean hasFocus) {
                Graphics2D g2 = smooth(g);
                g2.setFont(comboBox.getFont());
                g2.setColor(TEXT);
                Object value = comboBox.getSelectedItem();
                FontMetrics fm = g2.getFontMetrics();
                int y = bounds.y + (bounds.height + fm.getAscent() - fm.getDescent()) / 2;
                g2.drawString(value == null ? "" : value.toString(), bounds.x + 8, y);
                g2.dispose();
            }
        });
        // 펼친 목록도 어두운 색으로
        cb.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setBackground(selected ? PRIMARY_DARK : SURFACE_LIGHT);
                setForeground(TEXT);
                setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                return this;
            }
        });
        return cb;
    }

    // 둥근 모서리 카드 패널
    public static RoundPanel card() {
        RoundPanel p = new RoundPanel(SURFACE, BORDER);
        p.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        return p;
    }

    // 스크롤 영역을 어두운 색과 얇은 스크롤바로
    public static JScrollPane scroll(JComponent content) {
        JScrollPane sp = new JScrollPane(content);
        sp.setBorder(BorderFactory.createLineBorder(BORDER));
        sp.getViewport().setBackground(SURFACE_LIGHT);
        styleScrollBar(sp.getVerticalScrollBar());
        styleScrollBar(sp.getHorizontalScrollBar());
        return sp;
    }

    private static void styleScrollBar(JScrollBar bar) {
        bar.setPreferredSize(new Dimension(10, 10));
        bar.setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                thumbColor = DISABLED_BUTTON;
                trackColor = SURFACE_LIGHT;
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return zeroButton();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return zeroButton();
            }

            private JButton zeroButton() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }
        });
    }

    // 그림을 부드럽게 그리도록 설정한 Graphics2D (다 쓰면 dispose)
    public static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g2;
    }

    public static Color brighter(Color c) {
        return new Color(Math.min(255, c.getRed() + 30), Math.min(255, c.getGreen() + 30),
                Math.min(255, c.getBlue() + 30), c.getAlpha());
    }

    public static Color alpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    // ===== 직접 그리는 컴포넌트 =====

    /** 둥근 사각형 버튼. 마우스를 올리면 밝게, 누르면 어둡게, 비활성이면 회색 */
    public static class RoundButton extends JButton {
        private Color color;
        private Color outline;   // 선택된 아이템처럼 강조할 때 테두리 색 (없으면 null)
        private boolean hover = false;

        public RoundButton(String text, Color color) {
            super(text);
            this.color = color;
            setFont(BODY_BOLD);
            setForeground(Color.WHITE);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        public void setColor(Color color) {
            this.color = color;
            repaint();
        }

        public void setOutline(Color outline) {
            this.outline = outline;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            Color fill;
            if (!isEnabled()) fill = DISABLED_BUTTON;
            else if (getModel().isPressed()) fill = color.darker();
            else if (hover) fill = brighter(color);
            else fill = color;
            int w = getWidth(), h = getHeight();
            g2.setPaint(new GradientPaint(0, 0, brighter(fill), 0, h, fill));
            g2.fillRoundRect(0, 0, w, h, 14, 14);
            if (outline != null) {
                g2.setColor(outline);
                g2.setStroke(new BasicStroke(3f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, 14, 14);
            } else {
                g2.setColor(new Color(255, 255, 255, 40));
                g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
            }
            g2.dispose();
            setForeground(isEnabled() ? Color.WHITE : TEXT_MUTED);
            super.paintComponent(g);
        }
    }

    /** 둥근 모서리 패널. 바탕색과 테두리색을 정할 수 있다 */
    public static class RoundPanel extends JPanel {
        private final Color fill;
        private final Color line;

        public RoundPanel(Color fill, Color line) {
            this.fill = fill;
            this.line = line;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 18, 18);
            if (line != null) {
                g2.setColor(line);
                g2.drawRoundRect(0, 0, w - 1, h - 1, 18, 18);
            }
            g2.dispose();
        }
    }

    /** 창 전체 배경: 위에서 아래로 어두운 그라데이션과 옅은 점 무늬 */
    public static class BackgroundPanel extends JPanel {
        public BackgroundPanel(LayoutManager layout) {
            super(layout);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            g2.setPaint(new GradientPaint(0, 0, BACKGROUND, 0, h, BACKGROUND_2));
            g2.fillRect(0, 0, w, h);
            g2.setColor(new Color(255, 255, 255, 110));
            for (int y = 14; y < h; y += 28) {
                for (int x = ((y / 28) % 2) * 14 + 14; x < w; x += 28) {
                    g2.fillOval(x, y, 5, 5);
                }
            }
            g2.dispose();
        }
    }
}

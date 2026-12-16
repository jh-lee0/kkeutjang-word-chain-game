package client;

import java.awt.AWTEvent;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GraphicsConfiguration;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * 모든 화면이 같이 쓰는 색, 글꼴, 컴포넌트 스타일.
 * 테마: 폭탄 돌리기 (도트). 도트 글꼴, 각진 테두리, 픽셀로 뭉갠 그림을 쓴다.
 */
public final class Theme {
    // 색상 (16색 도트 팔레트에서 골랐다)
    public static final Color BACKGROUND = new Color(26, 28, 44);
    public static final Color BACKGROUND_2 = new Color(41, 54, 111);
    public static final Color SURFACE = new Color(51, 60, 87);
    public static final Color SURFACE_LIGHT = new Color(38, 43, 68);
    public static final Color PRIMARY = new Color(239, 125, 87);
    public static final Color PRIMARY_DARK = new Color(177, 62, 83);
    public static final Color ACCENT = new Color(255, 205, 117);
    public static final Color DANGER = new Color(220, 70, 90);
    public static final Color SUCCESS = new Color(56, 183, 100);
    public static final Color INFO = new Color(65, 166, 246);
    public static final Color TEXT = new Color(244, 244, 244);
    public static final Color TEXT_MUTED = new Color(148, 176, 194);
    public static final Color BORDER = new Color(15, 15, 27);          // 도트 외곽선
    public static final Color DISABLED_BUTTON = new Color(86, 108, 134);
    public static final Color NEUTRAL = new Color(59, 93, 201);

    // 참가자 자리마다 쓰는 색 (0번 자리부터)
    public static final Color[] SEAT_COLORS = {
            new Color(239, 125, 87), new Color(65, 166, 246), new Color(56, 183, 100), new Color(177, 62, 83)
    };

    // 글꼴
    // 갈무리 도트 글꼴 (client/font 폴더). 읽지 못하면 맑은 고딕으로 대신한다
    private static final Font PIXEL = loadFont("Galmuri14.ttf");
    private static final Font PIXEL_BOLD = loadFont("Galmuri11-Bold.ttf");
    public static final Font LOGO = PIXEL_BOLD.deriveFont(55f);
    public static final Font TITLE = PIXEL_BOLD.deriveFont(22f);
    public static final Font HEADING = PIXEL.deriveFont(14f);
    public static final Font BODY = PIXEL.deriveFont(14f);
    public static final Font BODY_BOLD = PIXEL.deriveFont(14f);
    public static final Font SMALL = PIXEL_BOLD.deriveFont(11f);
    public static final Font WORD = PIXEL_BOLD.deriveFont(44f);

    private static Font loadFont(String file) {
        try (java.io.InputStream in = Theme.class.getResourceAsStream("font/" + file)) {
            if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (Exception e) {
            System.out.println("글꼴을 읽지 못했습니다: " + file);
        }
        return new Font("맑은 고딕", Font.BOLD, 12);
    }

    private Theme() {}

    static {
        installButtonSounds();
    }

    /**
     * 프로그램 안의 모든 버튼(콤보 상자 포함)에 누름 소리를 단다.
     * 버튼마다 따로 달지 않고 마우스와 키보드 이벤트를 한곳에서 받는다.
     * 누르는 순간 메뉴 선택음, 비활성 버튼을 누르면 거부음.
     */
    private static void installButtonSounds() {
        Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
            if (e instanceof MouseEvent) {
                MouseEvent m = (MouseEvent) e;
                if (m.getButton() != MouseEvent.BUTTON1) return;
                Component c = m.getComponent();
                AbstractButton button = c instanceof AbstractButton ? (AbstractButton) c : null;
                Component combo = c instanceof JComboBox ? c : SwingUtilities.getAncestorOfClass(JComboBox.class, c);
                Component target = combo != null ? combo : button;
                if (target == null) return;
                if (m.getID() == MouseEvent.MOUSE_PRESSED) {
                    if (target.isEnabled()) Sound.press();
                    else Sound.deny();
                }
            } else if (e instanceof KeyEvent) {
                KeyEvent k = (KeyEvent) e;
                if (k.getKeyCode() != KeyEvent.VK_SPACE || !(k.getComponent() instanceof AbstractButton)) return;
                AbstractButton b = (AbstractButton) k.getComponent();
                if (!b.isEnabled()) return;
                if (k.getID() == KeyEvent.KEY_PRESSED && !b.getModel().isPressed()) Sound.press();
            }
        }, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
    }

    /**
     * 화면을 바꿀 때 새 창을 이전 창이 있던 자리에 둔다 (매번 화면 가운데로 튀지 않게).
     * 창 크기가 달라도 가운데를 맞추고, 화면(작업 표시줄 제외) 밖으로 나가지 않게 당긴다.
     * 그래서 창을 화면 왼쪽 절반에 붙여 두었다면 다음 창도 왼쪽에 뜬다.
     */
    public static void placeLike(Window next, Window prev) {
        if (prev == null) {
            next.setLocationRelativeTo(null);
            return;
        }
        Rectangle p = prev.getBounds();
        GraphicsConfiguration gc = prev.getGraphicsConfiguration();
        Rectangle screen = gc.getBounds();
        Insets bar = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        int x = p.x + (p.width - next.getWidth()) / 2;
        int y = p.y + (p.height - next.getHeight()) / 2;
        x = fit(x, screen.x + bar.left, screen.x + screen.width - bar.right - next.getWidth());
        y = fit(y, screen.y + bar.top, screen.y + screen.height - bar.bottom - next.getHeight());
        next.setLocation(x, y);
    }

    // value를 [min, max] 안으로. 창이 화면보다 크면 왼쪽(위쪽)에 맞춘다
    private static int fit(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    /** 알림 창. 기본 알림 창 대신 도트 모양 창과 도트 버튼을 쓴다. Enter나 Esc로도 닫힌다 */
    public static void message(Component parent, String title, String text, boolean error) {
        Window owner = parent == null || parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, title, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        JPanel root = new BackgroundPanel(new BorderLayout(0, 14));
        root.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        dialog.setContentPane(root);

        root.add(label(title, TITLE, error ? DANGER : ACCENT), BorderLayout.NORTH);
        JPanel body = card();
        body.setLayout(new BorderLayout());
        body.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));
        String html = text.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>");
        body.add(label("<html>" + html + "</html>", BODY, TEXT), BorderLayout.CENTER);
        root.add(body, BorderLayout.CENTER);

        RoundButton ok = button("확인", error ? DANGER : PRIMARY);
        ok.setPreferredSize(new Dimension(96, 40));
        ok.addActionListener(e -> dialog.dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttons.setOpaque(false);
        buttons.add(ok);
        root.add(buttons, BorderLayout.SOUTH);

        AbstractAction press = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                ok.doClick();
            }
        };
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "ok");
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "ok");
        root.getActionMap().put("ok", press);

        dialog.pack();
        dialog.setSize(Math.max(340, dialog.getWidth()), dialog.getHeight());
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(parent);
        if (error) Sound.wrong();
        dialog.setVisible(true);
    }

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
                BorderFactory.createLineBorder(BORDER, 3), BorderFactory.createEmptyBorder(0, 8, 0, 8)));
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

    // 0~100 크기 조절 막대. 홈은 어두운 칸, 채워진 부분은 주황, 손잡이는 노란 도트 상자
    public static javax.swing.JSlider slider(int value) {
        javax.swing.JSlider s = new javax.swing.JSlider(0, 100, value);
        s.setOpaque(false);
        s.setFocusable(false);
        s.setUI(new javax.swing.plaf.basic.BasicSliderUI(s) {
            @Override
            protected Dimension getThumbSize() {
                return new Dimension(14, 22);
            }

            @Override
            public void paintTrack(Graphics g) {
                int y = trackRect.y + trackRect.height / 2 - 4;
                int filled = thumbRect.x + thumbRect.width / 2 - trackRect.x;
                g.setColor(BORDER);
                g.fillRect(trackRect.x - 3, y - 3, trackRect.width + 6, 14);
                g.setColor(SURFACE_LIGHT);
                g.fillRect(trackRect.x, y, trackRect.width, 8);
                g.setColor(slider.isEnabled() ? PRIMARY : DISABLED_BUTTON);
                g.fillRect(trackRect.x, y, filled, 8);
            }

            @Override
            public void paintThumb(Graphics g) {
                pixelBox((Graphics2D) g, thumbRect.x, thumbRect.y, thumbRect.width, thumbRect.height,
                        slider.isEnabled() ? ACCENT : DISABLED_BUTTON, false);
            }

            @Override
            public void paintFocus(Graphics g) {
            }
        });
        return s;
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

    // 도트 느낌: 가장자리를 부드럽게 하지 않고 픽셀 그대로 그리는 Graphics2D (다 쓰면 dispose)
    public static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g2;
    }

    /** 도트 상자: 채운 사각형에 검은 외곽선, 위·왼쪽 밝은 선, 아래·오른쪽 어두운 선 (눌리면 반대) */
    public static void pixelBox(Graphics2D g, int x, int y, int w, int h, Color fill, boolean pressed) {
        g.setColor(BORDER);
        g.fillRect(x, y, w, h);
        g.setColor(fill);
        g.fillRect(x + 3, y + 3, w - 6, h - 6);
        Color light = brighter(brighter(fill)), dark = fill.darker();
        g.setColor(pressed ? dark : light);
        g.fillRect(x + 3, y + 3, w - 6, 3);
        g.fillRect(x + 3, y + 3, 3, h - 6);
        g.setColor(pressed ? light : dark);
        g.fillRect(x + 3, y + h - 6, w - 6, 3);
        g.fillRect(x + w - 6, y + 3, 3, h - 6);
    }

    public static Color brighter(Color c) {
        return new Color(Math.min(255, c.getRed() + 30), Math.min(255, c.getGreen() + 30),
                Math.min(255, c.getBlue() + 30), c.getAlpha());
    }

    public static Color mix(Color a, Color b, float t) {
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    public static Color alpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    // ===== 직접 그리는 컴포넌트 =====

    /**
     * 도트 버튼. 아래쪽에 두께가 있어서 누르면 버튼이 아래로 들어간다.
     * 마우스를 올리면 밝게, 비활성이면 회색. 누르면 선택음 (비활성 버튼을 누르면 거부음)
     */
    public static class RoundButton extends JButton {
        private static final int DEPTH = 4;   // 버튼 두께 (눌리면 이만큼 내려간다)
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

        // Enter 등 코드로 누를 때도 눌림 모양과 선택음를 낸다 (마우스로 누를 때 소리는 installButtonSounds)
        @Override
        public void doClick(int pressTime) {
            if (isEnabled()) Sound.click();
            super.doClick(Math.max(pressTime, 110));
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
            boolean pressed = getModel().isArmed() && getModel().isPressed();
            int w = getWidth(), h = getHeight();
            int top = pressed ? DEPTH : 0;        // 눌리면 윗면이 두께만큼 내려온다
            int faceH = h - DEPTH;
            // 버튼 두께 (윗면 아래로 보이는 어두운 옆면)
            g2.setColor(BORDER);
            g2.fillRect(0, DEPTH, w, faceH);
            g2.setColor(fill.darker().darker());
            g2.fillRect(3, faceH, w - 6, DEPTH - 3 + 3);
            pixelBox(g2, 0, top, w, faceH, fill, pressed);
            if (outline != null) {
                g2.setColor(outline);
                g2.fillRect(0, top, w, 3);
                g2.fillRect(0, top + faceH - 3, w, 3);
                g2.fillRect(0, top, 3, faceH);
                g2.fillRect(w - 3, top, 3, faceH);
            }
            g2.dispose();
            setForeground(isEnabled() ? Color.WHITE : TEXT_MUTED);
            // 글자와 아이콘도 윗면과 같이 움직인다
            Graphics2D tg = (Graphics2D) g.create();
            tg.translate(0, top - DEPTH / 2);
            super.paintComponent(tg);
            tg.dispose();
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
            pixelBox(g2, 0, 0, getWidth(), getHeight(), fill, false);
            g2.dispose();
        }
    }

    /** 창 전체 배경: 위에서 아래로 어두운 그라데이션과 옅은 점 무늬 */
    public static class BackgroundPanel extends JPanel {
        private final boolean scenic;   // true면 밤 마을 무대 그림을 깐다 (로그인, 로비)

        public BackgroundPanel(LayoutManager layout) {
            this(layout, false);
        }

        public BackgroundPanel(LayoutManager layout, boolean scenic) {
            super(layout);
            this.scenic = scenic;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            // 계단처럼 끊어지는 그라데이션 (도트 하늘)
            int bands = 8;
            for (int i = 0; i < bands; i++) {
                float t = i / (float) (bands - 1);
                g2.setColor(mix(BACKGROUND, BACKGROUND_2, t));
                g2.fillRect(0, h * i / bands, w, h / bands + 1);
            }
            // 반짝이는 별 (위치는 고정, 4x4 도트)
            java.util.Random r = new java.util.Random(42);
            for (int i = 0; i < w * h / 9000; i++) {
                int x = r.nextInt(Math.max(1, w)) / 4 * 4, y = r.nextInt(Math.max(1, h)) / 4 * 4;
                g2.setColor(new Color(255, 255, 255, 40 + r.nextInt(80)));
                g2.fillRect(x, y, r.nextInt(3) == 0 ? 4 : 2, r.nextInt(3) == 0 ? 4 : 2);
            }
            if (scenic) {
                int scale = Math.max(3, (int) Math.ceil(h / 112.0));
                Images.drawBackground(g2, "stage", w, h, scale);
                g2.setColor(new Color(26, 28, 44, 90)); // 글자가 잘 보이게 살짝 어둡게
                g2.fillRect(0, 0, w, h);
            }
            g2.dispose();
        }
    }
}

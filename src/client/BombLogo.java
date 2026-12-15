package client;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * 로그인과 로비 화면 위쪽에 쓰는 폭탄 그림. 심지 불꽃이 계속 흔들린다.
 */
public class BombLogo extends JComponent {
    private final double radius;
    private final Timer frameTimer = new Timer(40, e -> repaint());

    public BombLogo(int size) {
        this.radius = size * 0.25; // 심지 불꽃과 그림자까지 칸 안에 들어가는 크기
        setPreferredSize(new Dimension(size, size));
        setOpaque(false);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        frameTimer.start();
    }

    @Override
    public void removeNotify() {
        frameTimer.stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        double cx = getWidth() / 2.0 - radius * 0.45;
        double cy = radius * 2.7;
        Art.bomb(g2, cx, cy, radius, 0.85, true, false, System.currentTimeMillis());
        g2.dispose();
    }
}

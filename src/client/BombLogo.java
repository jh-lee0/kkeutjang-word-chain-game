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
        long now = System.currentTimeMillis();
        int size = (int) (radius * 3.6);
        double cx = getWidth() / 2.0, cy = getHeight() / 2.0 + Math.sin(now / 300.0) * 3;
        // 뒤쪽에 은은한 불빛
        g2.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Double(cx, cy), size * 0.6f,
                new float[]{0f, 1f}, new java.awt.Color[]{Theme.alpha(Theme.PRIMARY, 90), Theme.alpha(Theme.PRIMARY, 0)}));
        g2.fill(new java.awt.geom.Ellipse2D.Double(cx - size * 0.6, cy - size * 0.6, size * 1.2, size * 1.2));
        Images.draw(g2, "bomb", cx, cy, size);
        g2.dispose();
    }
}

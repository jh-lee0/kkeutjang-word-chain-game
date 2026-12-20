package client;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.JComponent;
import javax.swing.Timer;

// 로그인·로비 화면 위 폭탄 그림 (심지 불꽃 애니메이션)
public class BombLogo extends JComponent {
    private final Timer frameTimer = new Timer(40, e -> repaint());

    public BombLogo(int size) {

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
        int scale = Math.max(2, getHeight() / 20);   // 16칸짜리 폭탄 그림을 창 크기에 맞게 정수 배로 키움
        double cx = getWidth() / 2.0, cy = getHeight() / 2.0 + ((now / 300) % 2 == 0 ? 0 : scale);
        Images.draw(g2, "bomb", cx, cy, scale);
        Images.draw(g2, (now / 110) % 2 == 0 ? "spark0" : "spark1", cx + 6.5 * scale, cy - 7 * scale, scale);
        g2.dispose();
    }
}

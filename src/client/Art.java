package client;

import common.Protocol;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.Icon;

/**
 * 게임에 쓰는 그림을 이미지 파일 없이 Java2D로 직접 그린다.
 * 폭탄, 타들어 가는 심지, 폭발, 하트, 아이템 아이콘, 왕관.
 */
public final class Art {
    private Art() {}

    // ===== 폭탄 =====

    /**
     * 폭탄 하나를 그린다.
     * @param fuseRatio 남은 심지 길이 (1 = 가득, 0 = 다 탐). 0보다 크고 lit이면 끝에 불꽃
     * @param lit       심지에 불이 붙었는지
     * @param danger    시간이 얼마 안 남아 몸통을 빨갛게 깜빡일지
     */
    public static void bomb(Graphics2D g, double cx, double cy, double r, double fuseRatio,
                            boolean lit, boolean danger, long now) {
        // 그림자
        g.setColor(new Color(0, 0, 0, 90));
        g.fill(new Ellipse2D.Double(cx - r * 0.9, cy + r * 0.78, r * 1.8, r * 0.42));

        // 심지 (뚜껑 위에서 오른쪽 위로 휘어진 곡선)
        double capX = cx + r * 0.55, capY = cy - r * 0.62;
        CubicCurve2D fuse = new CubicCurve2D.Double(
                capX + r * 0.18, capY - r * 0.18,
                capX + r * 0.55, capY - r * 0.75,
                capX + r * 0.05, capY - r * 1.05,
                capX + r * 0.70, capY - r * 1.30);
        Point2D tip = drawFuse(g, fuse, fuseRatio, r);

        // 뚜껑
        Graphics2D cap = (Graphics2D) g.create();
        cap.rotate(Math.toRadians(45), capX, capY);
        cap.setPaint(new GradientPaint((float) (capX - r * 0.3), 0, new Color(140, 146, 165),
                (float) (capX + r * 0.3), 0, new Color(70, 74, 90)));
        cap.fill(new RoundRectangle2D.Double(capX - r * 0.30, capY - r * 0.22, r * 0.60, r * 0.40, r * 0.12, r * 0.12));
        cap.dispose();

        // 몸통
        Color bodyLight = new Color(84, 89, 110);
        Color bodyDark = new Color(18, 19, 26);
        if (danger && (now / 250) % 2 == 0) {
            bodyLight = new Color(190, 60, 60);
            bodyDark = new Color(60, 12, 16);
        }
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx - r * 0.35, cy - r * 0.35), (float) (r * 1.4),
                new float[]{0f, 1f}, new Color[]{bodyLight, bodyDark}));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));

        // 반사광
        g.setColor(new Color(255, 255, 255, 70));
        g.fill(new Ellipse2D.Double(cx - r * 0.62, cy - r * 0.68, r * 0.55, r * 0.35));

        // 불꽃
        if (lit && tip != null) {
            spark(g, tip.getX(), tip.getY(), r * 0.38, now);
        }
    }

    // 심지 곡선 중 남은 부분만 그린다. 그린 심지 끝 좌표를 돌려준다
    private static Point2D drawFuse(Graphics2D g, CubicCurve2D c, double ratio, double r) {
        ratio = Math.max(0, Math.min(1, ratio));
        int steps = 40;
        int last = (int) Math.round(steps * ratio);
        Path2D path = new Path2D.Double();
        Point2D p = curvePoint(c, 0);
        path.moveTo(p.getX(), p.getY());
        for (int i = 1; i <= last; i++) {
            p = curvePoint(c, i / (double) steps);
            path.lineTo(p.getX(), p.getY());
        }
        g.setStroke(new BasicStroke((float) (r * 0.13), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(120, 92, 60));
        g.draw(path);
        g.setStroke(new BasicStroke((float) (r * 0.06), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                1f, new float[]{(float) (r * 0.1f), (float) (r * 0.1f)}, 0f));
        g.setColor(new Color(214, 176, 120));
        g.draw(path);
        g.setStroke(new BasicStroke(1f));
        return p;
    }

    private static Point2D curvePoint(CubicCurve2D c, double t) {
        double u = 1 - t;
        double x = u * u * u * c.getX1() + 3 * u * u * t * c.getCtrlX1() + 3 * u * t * t * c.getCtrlX2() + t * t * t * c.getX2();
        double y = u * u * u * c.getY1() + 3 * u * u * t * c.getCtrlY1() + 3 * u * t * t * c.getCtrlY2() + t * t * t * c.getY2();
        return new Point2D.Double(x, y);
    }

    // 심지 끝에서 튀는 불꽃. 시간에 따라 크기와 방향이 흔들린다
    public static void spark(Graphics2D g, double x, double y, double size, long now) {
        double flicker = 0.8 + 0.25 * Math.sin(now / 45.0) + 0.1 * Math.sin(now / 17.0);
        double s = size * flicker;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) (s * 1.8),
                new float[]{0f, 0.35f, 1f},
                new Color[]{new Color(255, 255, 220, 230), new Color(255, 170, 40, 150), new Color(255, 80, 0, 0)}));
        g.fill(new Ellipse2D.Double(x - s * 1.8, y - s * 1.8, s * 3.6, s * 3.6));

        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + now / 300.0;
            double len = s * (1.0 + 0.5 * Math.sin(now / 60.0 + i * 1.7));
            g.setColor(i % 2 == 0 ? new Color(255, 230, 120) : new Color(255, 140, 30));
            g.drawLine((int) (x + Math.cos(a) * s * 0.4), (int) (y + Math.sin(a) * s * 0.4),
                    (int) (x + Math.cos(a) * len), (int) (y + Math.sin(a) * len));
        }
        g.setStroke(new BasicStroke(1f));
    }

    // ===== 폭발 =====

    /** 폭발 연출. progress는 0(시작) ~ 1(끝) */
    public static void explosion(Graphics2D g, double cx, double cy, double progress) {
        double p = Math.max(0, Math.min(1, progress));
        double grow = 1 - Math.pow(1 - p, 3);         // 처음에 빠르게 커지고 천천히 멈춤
        int fade = (int) (255 * (1 - p));

        // 바깥 열기
        double outer = 40 + 150 * grow;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) outer,
                new float[]{0f, 0.5f, 1f},
                new Color[]{Theme.alpha(new Color(255, 240, 180), fade), Theme.alpha(new Color(255, 120, 20), fade * 2 / 3),
                        new Color(255, 60, 0, 0)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g.fill(new Ellipse2D.Double(cx - outer, cy - outer, outer * 2, outer * 2));

        // 뾰족한 폭발 모양
        double spike = 30 + 95 * grow;
        g.setColor(Theme.alpha(new Color(255, 200, 50), fade));
        g.fill(star(cx, cy, spike, spike * 0.55, 12, p * 0.6));
        g.setColor(Theme.alpha(new Color(255, 250, 230), fade));
        g.fill(star(cx, cy, spike * 0.55, spike * 0.3, 12, p * 0.6 + 0.2));

        // 연기 (뒤로 갈수록 진해졌다 사라짐)
        if (p > 0.3) {
            int smoke = (int) (120 * (1 - p));
            g.setColor(new Color(90, 90, 100, Math.max(0, smoke)));
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + 0.4;
                double d = 60 + 70 * grow;
                double sr = 18 + 22 * grow;
                g.fill(new Ellipse2D.Double(cx + Math.cos(a) * d - sr, cy + Math.sin(a) * d - sr, sr * 2, sr * 2));
            }
        }

        // 글자
        if (p < 0.8) {
            g.setFont(Theme.WORD.deriveFont((float) (30 + 26 * grow)));
            String text = "펑!";
            int tw = g.getFontMetrics().stringWidth(text);
            g.setColor(Theme.alpha(new Color(120, 20, 10), fade));
            g.drawString(text, (int) (cx - tw / 2.0) + 3, (int) (cy + 14) + 3);
            g.setColor(Theme.alpha(Color.WHITE, fade));
            g.drawString(text, (int) (cx - tw / 2.0), (int) (cy + 14));
        }
    }

    private static Path2D star(double cx, double cy, double outer, double inner, int points, double rotate) {
        Path2D path = new Path2D.Double();
        for (int i = 0; i < points * 2; i++) {
            double r = i % 2 == 0 ? outer : inner;
            double a = Math.PI * i / points + rotate;
            double x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.closePath();
        return path;
    }

    // ===== 작은 그림 =====

    /** 하트. filled가 false면 빈 하트(잃은 체력) */
    public static void heart(Graphics2D g, double x, double y, double s, boolean filled) {
        Path2D h = new Path2D.Double();
        h.moveTo(x + s / 2, y + s * 0.92);
        h.curveTo(x - s * 0.15, y + s * 0.45, x + s * 0.05, y - s * 0.05, x + s / 2, y + s * 0.25);
        h.curveTo(x + s * 0.95, y - s * 0.05, x + s * 1.15, y + s * 0.45, x + s / 2, y + s * 0.92);
        h.closePath();
        if (filled) {
            g.setPaint(new GradientPaint((float) x, (float) y, new Color(255, 110, 120),
                    (float) x, (float) (y + s), new Color(220, 40, 60)));
            g.fill(h);
        } else {
            g.setColor(new Color(255, 255, 255, 40));
            g.fill(h);
            g.setColor(new Color(255, 255, 255, 70));
            g.setStroke(new BasicStroke(1.2f));
            g.draw(h);
            g.setStroke(new BasicStroke(1f));
        }
    }

    /** 왕관 (승자 표시) */
    public static void crown(Graphics2D g, double cx, double cy, double w) {
        double h = w * 0.62;
        double x = cx - w / 2, y = cy - h / 2;
        Path2D c = new Path2D.Double();
        c.moveTo(x, y + h);
        c.lineTo(x, y + h * 0.25);
        c.lineTo(x + w * 0.27, y + h * 0.55);
        c.lineTo(x + w * 0.5, y);
        c.lineTo(x + w * 0.73, y + h * 0.55);
        c.lineTo(x + w, y + h * 0.25);
        c.lineTo(x + w, y + h);
        c.closePath();
        g.setPaint(new GradientPaint((float) x, (float) y, new Color(255, 230, 120),
                (float) x, (float) (y + h), new Color(230, 150, 20)));
        g.fill(c);
        g.setColor(new Color(255, 80, 90));
        double gem = w * 0.12;
        g.fill(new Ellipse2D.Double(cx - gem / 2, y + h * 0.62, gem, gem));
    }

    /** 아이템 아이콘. type은 Protocol.ITEM_* */
    public static void item(Graphics2D g, String type, double x, double y, double s) {
        switch (type) {
            case Protocol.ITEM_HEAL -> {
                // 해체 키트: 초록 구급 상자 + 흰 십자
                g.setPaint(new GradientPaint((float) x, (float) y, new Color(90, 230, 160),
                        (float) x, (float) (y + s), new Color(30, 160, 100)));
                g.fill(new RoundRectangle2D.Double(x + s * 0.08, y + s * 0.22, s * 0.84, s * 0.66, s * 0.18, s * 0.18));
                g.setColor(new Color(30, 140, 90));
                g.setStroke(new BasicStroke((float) (s * 0.08)));
                g.draw(new RoundRectangle2D.Double(x + s * 0.34, y + s * 0.08, s * 0.32, s * 0.2, s * 0.08, s * 0.08));
                g.setColor(Color.WHITE);
                g.fill(new RoundRectangle2D.Double(x + s * 0.42, y + s * 0.36, s * 0.16, s * 0.40, s * 0.05, s * 0.05));
                g.fill(new RoundRectangle2D.Double(x + s * 0.30, y + s * 0.48, s * 0.40, s * 0.16, s * 0.05, s * 0.05));
            }
            case Protocol.ITEM_HINT -> {
                // 탐지기: 돋보기
                g.setColor(new Color(200, 150, 90));
                g.setStroke(new BasicStroke((float) (s * 0.16), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine((int) (x + s * 0.62), (int) (y + s * 0.62), (int) (x + s * 0.9), (int) (y + s * 0.9));
                g.setPaint(new RadialGradientPaint(new Point2D.Double(x + s * 0.35, y + s * 0.32), (float) (s * 0.4),
                        new float[]{0f, 1f}, new Color[]{new Color(190, 230, 255), new Color(70, 150, 240)}));
                g.fill(new Ellipse2D.Double(x + s * 0.08, y + s * 0.08, s * 0.58, s * 0.58));
                g.setColor(new Color(230, 235, 245));
                g.setStroke(new BasicStroke((float) (s * 0.08)));
                g.draw(new Ellipse2D.Double(x + s * 0.08, y + s * 0.08, s * 0.58, s * 0.58));
            }
            case Protocol.ITEM_HALVE -> {
                // 심지 자르기: 가위
                g.setStroke(new BasicStroke((float) (s * 0.1), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(220, 225, 235));
                g.drawLine((int) (x + s * 0.32), (int) (y + s * 0.62), (int) (x + s * 0.85), (int) (y + s * 0.1));
                g.drawLine((int) (x + s * 0.68), (int) (y + s * 0.62), (int) (x + s * 0.15), (int) (y + s * 0.1));
                g.setColor(Theme.DANGER);
                g.setStroke(new BasicStroke((float) (s * 0.09)));
                g.draw(new Ellipse2D.Double(x + s * 0.08, y + s * 0.6, s * 0.3, s * 0.3));
                g.draw(new Ellipse2D.Double(x + s * 0.62, y + s * 0.6, s * 0.3, s * 0.3));
            }
            default -> { }
        }
        g.setStroke(new BasicStroke(1f));
    }

    // 버튼에 붙이는 아이템 아이콘
    public static Icon itemIcon(String type, int size) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = Theme.smooth(g);
                item(g2, type, x, y, size);
                g2.dispose();
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }

    public static String itemName(String type) {
        return switch (type) {
            case Protocol.ITEM_HEAL -> "해체 키트";
            case Protocol.ITEM_HINT -> "탐지기";
            case Protocol.ITEM_HALVE -> "심지 자르기";
            default -> type;
        };
    }

    public static String itemDescription(String type) {
        return switch (type) {
            case Protocol.ITEM_HEAL -> "체력 1 회복 (언제든)";
            case Protocol.ITEM_HINT -> "이어 갈 단어 하나 보기 (내 차례)";
            case Protocol.ITEM_HALVE -> "상대 남은 시간 절반 (상대 차례)";
            default -> "";
        };
    }
}

package client;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.Icon;

/**
 * client/img 폴더의 도트 그림을 불러와 정수 배율로 키워 그린다.
 * 도트가 뭉개지지 않도록 가장 가까운 픽셀 방식으로 키우고, 키운 그림은 cache에 보관해 다시 쓴다.
 * 그림 파일이 없으면 아무것도 그리지 않는다 (게임 진행에는 영향 없음).
 */
public final class Images {
    private static final Map<String, BufferedImage> originals = new HashMap<>();
    private static final Map<String, BufferedImage> scaled = new HashMap<>();

    private Images() {}

    // 원본 그림 (없으면 null)
    public static BufferedImage get(String name) {
        if (originals.containsKey(name)) return originals.get(name);
        BufferedImage img = null;
        try (InputStream in = Images.class.getResourceAsStream("img/" + name + ".png")) {
            if (in != null) img = ImageIO.read(in);
        } catch (IOException e) {
            System.out.println("그림을 읽지 못했습니다: " + name);
        }
        originals.put(name, img);
        return img;
    }

    // scale배로 키운 그림 (픽셀 하나가 scale x scale 칸이 된다)
    public static BufferedImage get(String name, int scale) {
        String key = name + "@" + scale;
        if (scaled.containsKey(key)) return scaled.get(key);
        BufferedImage src = get(name);
        BufferedImage out = null;
        if (src != null) {
            out = new BufferedImage(src.getWidth() * scale, src.getHeight() * scale, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(src, 0, 0, out.getWidth(), out.getHeight(), null);
            g.dispose();
        }
        scaled.put(key, out);
        return out;
    }

    // 가운데 좌표 기준으로 그리기
    public static void draw(Graphics2D g, String name, double cx, double cy, int scale) {
        BufferedImage img = get(name, scale);
        if (img == null) return;
        g.drawImage(img, (int) Math.round(cx - img.getWidth() / 2.0), (int) Math.round(cy - img.getHeight() / 2.0), null);
    }

    // 왼쪽 위 좌표 기준으로 그리기
    public static void drawAt(Graphics2D g, String name, double x, double y, int scale) {
        BufferedImage img = get(name, scale);
        if (img != null) g.drawImage(img, (int) Math.round(x), (int) Math.round(y), null);
    }

    // 배경 그림을 아래쪽에 붙여 가로로 이어 붙인다 (창이 넓어도 빈 곳이 없게)
    public static void drawBackground(Graphics2D g, String name, int w, int h, int scale) {
        BufferedImage img = get(name, scale);
        if (img == null) return;
        int y = h - img.getHeight();
        int x0 = (w - img.getWidth()) / 2;
        while (x0 > 0) x0 -= img.getWidth();
        for (int x = x0; x < w; x += img.getWidth()) {
            g.drawImage(img, x, y, null);
        }
    }

    public static Icon icon(String name, int scale) {
        BufferedImage img = get(name, scale);
        int w = img == null ? 0 : img.getWidth(), h = img == null ? 0 : img.getHeight();
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                if (img != null) g.drawImage(img, x, y, null);
            }

            @Override
            public int getIconWidth() {
                return w;
            }

            @Override
            public int getIconHeight() {
                return h;
            }
        };
    }
}

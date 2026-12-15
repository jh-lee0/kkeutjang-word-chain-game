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
 * client/img 폴더의 그림을 불러와 크기별로 저장해 두고 그린다.
 * 같은 크기를 매 화면마다 다시 줄이지 않도록, 한 번 줄인 그림은 cache에 보관한다.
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

    // size x size 크기로 부드럽게 줄인 그림
    public static BufferedImage get(String name, int size) {
        String key = name + "@" + size;
        if (scaled.containsKey(key)) return scaled.get(key);
        BufferedImage src = get(name);
        BufferedImage out = src == null ? null : smoothScale(src, size);
        scaled.put(key, out);
        return out;
    }

    // 도트 느낌: grid x grid 칸으로 뭉갠 뒤 size 크기로 칸을 그대로 키운다
    public static BufferedImage pixel(String name, int grid, int size) {
        String key = name + "#" + grid + "@" + size;
        if (scaled.containsKey(key)) return scaled.get(key);
        BufferedImage src = get(name);
        BufferedImage out = null;
        if (src != null) {
            BufferedImage small = smoothScale(src, grid);
            // 반투명 가장자리는 없애서 칸 경계가 또렷하게 보이게 한다
            for (int y = 0; y < grid; y++) {
                for (int x = 0; x < grid; x++) {
                    int argb = small.getRGB(x, y);
                    int a = argb >>> 24;
                    small.setRGB(x, y, a < 110 ? 0 : (argb | 0xFF000000));
                }
            }
            out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(small, 0, 0, size, size, null);
            g.dispose();
        }
        scaled.put(key, out);
        return out;
    }

    // 가운데 좌표 기준으로 그리기
    // 도트 테마: 모든 그림을 PIXEL_GRID 칸으로 뭉개서 그린다
    private static final int PIXEL_GRID = 18;

    public static void draw(Graphics2D g, String name, double cx, double cy, int size) {
        drawImage(g, pixel(name, PIXEL_GRID, size), cx, cy);
    }

    public static void drawPixel(Graphics2D g, String name, int grid, double cx, double cy, int size) {
        drawImage(g, pixel(name, grid, size), cx, cy);
    }

    private static void drawImage(Graphics2D g, BufferedImage img, double cx, double cy) {
        if (img == null) return;
        g.drawImage(img, (int) Math.round(cx - img.getWidth() / 2.0), (int) Math.round(cy - img.getHeight() / 2.0), null);
    }

    public static Icon icon(String name, int size) {
        return imageIcon(pixel(name, PIXEL_GRID, size), size);
    }

    public static Icon pixelIcon(String name, int grid, int size) {
        return imageIcon(pixel(name, grid, size), size);
    }

    private static Icon imageIcon(BufferedImage img, int size) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                if (img != null) g.drawImage(img, x, y, null);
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

    // 크게 한 번에 줄이면 거칠어지므로 절반씩 여러 번 줄인다
    private static BufferedImage smoothScale(BufferedImage src, int size) {
        BufferedImage cur = src;
        int w = src.getWidth();
        while (w / 2 >= size) {
            w /= 2;
            cur = resize(cur, w);
        }
        return resize(cur, size);
    }

    private static BufferedImage resize(BufferedImage src, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, size, size, null);
        g.dispose();
        return out;
    }

    // 이름마다 늘 같은 동물 얼굴이 나오게 한다 (모든 클라이언트에서 같음)
    private static final String[] AVATARS = {"dog", "cat", "rabbit", "fox", "bear", "panda", "tiger", "frog"};

    // 방 명단 순서대로 이름에 맞는 얼굴을 고르되, 이미 쓴 얼굴이면 다음 얼굴로 넘겨 같은 방에서 겹치지 않게 한다
    public static String avatarFor(java.util.List<String> players, String name) {
        boolean[] used = new boolean[AVATARS.length];
        for (String p : players) {
            int h = 0;
            for (char c : p.toCharArray()) h = h * 31 + c;
            int idx = Math.floorMod(h, AVATARS.length);
            while (used[idx]) idx = (idx + 1) % AVATARS.length;
            used[idx] = true;
            if (p.equals(name)) return AVATARS[idx];
        }
        return AVATARS[0];
    }
}

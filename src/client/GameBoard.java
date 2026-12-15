package client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * 게임판 그림. 탁자 둘레에 참가자 자리 4개가 있고, 차례인 사람 앞으로 폭탄이 넘어간다.
 * 남은 시간은 타들어 가는 심지로, 시간 초과는 폭발로, 채팅은 말풍선으로 보여 준다.
 *
 * 게임 상태는 GameClient가 서버 메시지를 받을 때 setter로 넣어 주고,
 * 여기서는 그 상태를 1초에 30번 다시 그려 애니메이션을 만든다.
 */
public class GameBoard extends JComponent {
    private static final int MAX_SEATS = 4;
    private static final int HEADER = 112;          // 위쪽 제시어 영역 높이
    private static final int CARD_W = 156, CARD_H = 106;
    private static final int BOMB_R = 32;
    private static final long EXPLOSION_MS = 1000;
    private static final long BUBBLE_MS = 3500;
    private static final long POPUP_MS = 1300;

    // 게임 상태
    private List<String> players = new ArrayList<>();
    private Map<String, Integer> hp = new HashMap<>();
    private String me = "";
    private int maxHp;
    private final int timeLimit;
    private String currentTurn = "";
    private boolean running = false;
    private String winner = null;
    private int remaining;          // 서버가 마지막으로 알려 준 남은 초
    private long remainingAt;       // 그 값을 받은 시각 (심지를 부드럽게 줄이는 데 씀)

    // 위쪽 제시어 영역
    private String word = "대기 중";
    private boolean highlightLast = false;   // 단어 끝 글자를 강조할지
    private String sub = "";
    private Color subColor = Theme.TEXT_MUTED;

    // 애니메이션 상태
    private double bombX = Double.NaN, bombY = Double.NaN;
    private String explodeName = null;
    private long explodeAt = 0;
    private final Map<String, Bubble> bubbles = new HashMap<>();
    private final List<Popup> popups = new ArrayList<>();
    private final Timer frameTimer = new Timer(33, e -> repaint()); // 약 30fps

    private record Bubble(String text, long at) {}
    private record Popup(String name, String text, Color color, long at) {}

    public GameBoard(int timeLimit, int maxHp) {
        this.timeLimit = timeLimit;
        this.maxHp = maxHp;
        this.remaining = timeLimit;
        setPreferredSize(new Dimension(700, 460));
    }

    @Override
    public void addNotify() {
        super.addNotify();
        frameTimer.start();
    }

    @Override
    public void removeNotify() {
        frameTimer.stop(); // 창이 닫히면 다시 그리기를 멈춘다
        super.removeNotify();
    }

    // ===== GameClient가 부르는 setter =====

    public void setPlayers(List<String> players, Map<String, Integer> hp, String me) {
        this.players = new ArrayList<>(players);
        this.hp = new HashMap<>(hp);
        this.me = me;
    }

    public void setState(String currentTurn, boolean running) {
        this.currentTurn = currentTurn;
        this.running = running;
        if (running) winner = null;
    }

    public void setTime(int sec) {
        remaining = sec;
        remainingAt = System.currentTimeMillis();
    }

    public void setHeader(String word, boolean highlightLast, String sub, Color subColor) {
        this.word = word;
        this.highlightLast = highlightLast;
        this.sub = sub;
        this.subColor = subColor;
    }

    public void setWinner(String winner) {
        this.winner = winner;
        this.running = false;
    }

    public void explode(String name) {
        explodeName = name;
        explodeAt = System.currentTimeMillis();
    }

    public void bubble(String name, String text) {
        bubbles.put(name, new Bubble(text, System.currentTimeMillis()));
    }

    public void popup(String name, String text, Color color) {
        popups.add(new Popup(name, text, color, System.currentTimeMillis()));
    }

    // ===== 그리기 =====

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        long now = System.currentTimeMillis();
        int w = getWidth(), h = getHeight();

        // 폭발 직후 잠깐 화면을 흔든다
        double ep = explodeName == null ? 1 : (now - explodeAt) / (double) EXPLOSION_MS;
        if (ep < 0.35) {
            double power = 7 * (1 - ep / 0.35);
            g2.translate(Math.sin(now / 15.0) * power, Math.cos(now / 11.0) * power);
        }

        drawHeader(g2, w);
        double cx = w / 2.0, cy = tableCenterY(h);
        drawTable(g2, w, h, cx, cy);
        for (int i = 0; i < MAX_SEATS; i++) {
            drawSeat(g2, i, seat(i, w, h), now);
        }
        drawBomb(g2, w, h, cx, cy, now);
        if (ep < 1) {
            int idx = players.indexOf(explodeName);
            if (idx >= 0) {
                Point2D p = seat(idx, w, h);
                Art.explosion(g2, p.getX(), p.getY(), ep);
            }
        }
        drawPopups(g2, w, h, now);
        drawBubbles(g2, w, h, now);
        if (winner != null) drawWinner(g2, cx, cy);
        g2.dispose();
    }

    private double tableCenterY(int h) {
        return HEADER + (h - HEADER) / 2.0;
    }

    // 자리 i의 가운데 좌표. 왼쪽 위부터 시계 방향 (폭탄도 이 순서로 돈다)
    private Point2D seat(int i, int w, int h) {
        double cx = w / 2.0, cy = tableCenterY(h);
        double dx = Math.min(w * 0.31, 250), dy = Math.max(70, (h - HEADER) * 0.26);
        return switch (i) {
            case 0 -> new Point2D.Double(cx - dx, cy - dy);
            case 1 -> new Point2D.Double(cx + dx, cy - dy);
            case 2 -> new Point2D.Double(cx + dx, cy + dy);
            default -> new Point2D.Double(cx - dx, cy + dy);
        };
    }

    // 제시어 판: 가운데 큰 글씨로 마지막 단어, 아래에 차례 안내
    private void drawHeader(Graphics2D g, int w) {
        g.setFont(Theme.WORD);
        FontMetrics fm = g.getFontMetrics();
        int textW = fm.stringWidth(word);
        int plateW = Math.max(320, textW + 90), plateH = 62;
        int px = (w - plateW) / 2, py = 6;

        g.setColor(Theme.SURFACE);
        g.fillRoundRect(px, py, plateW, plateH, 22, 22);
        g.setStroke(new BasicStroke(2f));
        g.setColor(running ? Theme.PRIMARY : Theme.BORDER);
        g.drawRoundRect(px, py, plateW, plateH, 22, 22);
        g.setStroke(new BasicStroke(1f));

        int tx = (w - textW) / 2, ty = py + (plateH + fm.getAscent() - fm.getDescent()) / 2;
        if (highlightLast && word.length() > 1) {
            String head = word.substring(0, word.length() - 1);
            String last = word.substring(word.length() - 1);
            g.setColor(Theme.TEXT);
            g.drawString(head, tx, ty);
            g.setColor(Theme.ACCENT);
            g.drawString(last, tx + fm.stringWidth(head), ty);
        } else {
            g.setColor(Theme.TEXT);
            g.drawString(word, tx, ty);
        }

        g.setFont(Theme.HEADING);
        fm = g.getFontMetrics();
        g.setColor(subColor);
        g.drawString(sub, (w - fm.stringWidth(sub)) / 2, py + plateH + 26);
    }

    // 가운데 탁자: 어두운 원판에 노란 점선 경고 띠
    private void drawTable(Graphics2D g, int w, int h, double cx, double cy) {
        double rx = Math.min(w * 0.25, 210), ry = Math.max(60, (h - HEADER) * 0.34);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy - ry * 0.3), (float) rx,
                new float[]{0f, 1f}, new Color[]{new Color(58, 52, 66), new Color(30, 28, 38)}));
        g.fill(new Ellipse2D.Double(cx - rx, cy - ry, rx * 2, ry * 2));
        g.setColor(new Color(80, 74, 92));
        g.setStroke(new BasicStroke(3f));
        g.draw(new Ellipse2D.Double(cx - rx, cy - ry, rx * 2, ry * 2));
        g.setColor(Theme.alpha(Theme.ACCENT, 70));
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{10f, 8f}, 0f));
        g.draw(new Ellipse2D.Double(cx - rx * 0.82, cy - ry * 0.82, rx * 1.64, ry * 1.64));
        g.setStroke(new BasicStroke(1f));
    }

    private void drawSeat(Graphics2D g, int i, Point2D center, long now) {
        double x = center.getX() - CARD_W / 2.0, y = center.getY() - CARD_H / 2.0;
        RoundRectangle2D card = new RoundRectangle2D.Double(x, y, CARD_W, CARD_H, 20, 20);

        if (i >= players.size()) {
            g.setColor(new Color(255, 255, 255, 12));
            g.fill(card);
            g.setColor(Theme.BORDER);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{6f, 6f}, 0f));
            g.draw(card);
            g.setStroke(new BasicStroke(1f));
            drawCentered(g, "빈 자리", Theme.BODY_BOLD, Theme.TEXT_MUTED, center.getX(), center.getY() + 5);
            return;
        }

        String name = players.get(i);
        int life = hp.getOrDefault(name, maxHp);
        boolean out = life <= 0;
        boolean turn = running && name.equals(currentTurn);
        Color seatColor = out ? new Color(90, 92, 104) : Theme.SEAT_COLORS[i];

        // 차례인 자리는 주황빛이 번진다
        if (turn) {
            double pulse = 0.5 + 0.5 * Math.sin(now / 180.0);
            for (int k = 3; k >= 1; k--) {
                g.setColor(Theme.alpha(Theme.PRIMARY, (int) ((25 + 25 * pulse) / k)));
                g.fill(new RoundRectangle2D.Double(x - k * 4, y - k * 4, CARD_W + k * 8, CARD_H + k * 8, 26, 26));
            }
        }
        g.setColor(out ? new Color(30, 31, 40, 230) : new Color(35, 37, 49, 240));
        g.fill(card);
        g.setStroke(new BasicStroke(turn ? 3f : 1.5f));
        g.setColor(turn ? Theme.PRIMARY : Theme.BORDER);
        g.draw(card);
        g.setStroke(new BasicStroke(1f));

        // 얼굴 (이름 첫 글자)
        double ax = center.getX(), ay = y + 30, ar = 21;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(ax - 6, ay - 8), (float) (ar * 1.4),
                new float[]{0f, 1f}, new Color[]{Theme.brighter(Theme.brighter(seatColor)), seatColor.darker()}));
        g.fill(new Ellipse2D.Double(ax - ar, ay - ar, ar * 2, ar * 2));
        drawCentered(g, name.substring(0, 1), Theme.HEADING, Color.WHITE, ax, ay + 6);
        if (out) {
            g.setColor(Theme.DANGER);
            g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawLine((int) (ax - 13), (int) (ay - 13), (int) (ax + 13), (int) (ay + 13));
            g.drawLine((int) (ax + 13), (int) (ay - 13), (int) (ax - 13), (int) (ay + 13));
            g.setStroke(new BasicStroke(1f));
        }
        if (name.equals(winner)) {
            Art.crown(g, ax, ay - ar - 8, 30);
        }

        // 꼬리표: 방장, 나
        if (i == 0) tag(g, "방장", Theme.ACCENT, new Color(60, 40, 0), x + 8, y + 8);
        if (name.equals(me)) tag(g, "나", Theme.INFO, Color.WHITE, x + CARD_W - 30, y + 8);

        // 이름
        drawCentered(g, name, Theme.BODY_BOLD, out ? Theme.TEXT_MUTED : Theme.TEXT, center.getX(), y + 72);

        // 체력 (탈락하면 글자로)
        if (out) {
            drawCentered(g, "탈락", Theme.BODY_BOLD, Theme.DANGER, center.getX(), y + 95);
        } else {
            int size = 14, gap = 3;
            double total = maxHp * size + (maxHp - 1) * gap;
            double hx = center.getX() - total / 2;
            for (int k = 0; k < maxHp; k++) {
                Art.heart(g, hx + k * (size + gap), y + 81, size, k < life);
            }
        }
    }

    private void tag(Graphics2D g, String text, Color bg, Color fg, double x, double y) {
        g.setFont(Theme.SMALL);
        int tw = g.getFontMetrics().stringWidth(text);
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Double(x, y, tw + 12, 18, 10, 10));
        g.setColor(fg);
        g.drawString(text, (float) (x + 6), (float) (y + 13));
    }

    // 폭탄: 게임 중에는 차례인 사람 앞으로 미끄러지듯 넘어가고, 대기 중에는 탁자 가운데
    private void drawBomb(Graphics2D g, int w, int h, double cx, double cy, long now) {
        double tx = cx, ty = cy;
        int idx = running ? players.indexOf(currentTurn) : -1;
        if (idx >= 0) {
            Point2D s = seat(idx, w, h);
            tx = s.getX() + (cx - s.getX()) * 0.47;
            ty = s.getY() + (cy - s.getY()) * 0.47;
        }
        if (Double.isNaN(bombX)) {
            bombX = tx;
            bombY = ty;
        }
        bombX += (tx - bombX) * 0.18;
        bombY += (ty - bombY) * 0.18;

        // 폭발 중에는 폭탄을 잠깐 숨겼다가 다음 사람 앞에서 다시 나타난다
        boolean exploding = explodeName != null && now - explodeAt < EXPLOSION_MS * 0.5;
        if (exploding) return;

        double ratio = 1;
        boolean danger = false;
        if (running) {
            double elapsed = (now - remainingAt) / 1000.0;
            double left = Math.max(remaining - 1, remaining - elapsed);
            ratio = Math.max(0, left) / timeLimit;
            danger = remaining * 3 <= timeLimit;
        }
        Art.bomb(g, bombX, bombY, BOMB_R, ratio, running, danger, now);
        if (running) {
            drawCentered(g, String.valueOf(remaining), Theme.HEADING.deriveFont(18f),
                    danger ? new Color(255, 220, 220) : Color.WHITE, bombX, bombY + 7);
        }
    }

    // 자리 위로 떠오르며 사라지는 글자 (정답, 아이템, 체력 변화)
    private void drawPopups(Graphics2D g, int w, int h, long now) {
        Iterator<Popup> it = popups.iterator();
        while (it.hasNext()) {
            Popup p = it.next();
            double t = (now - p.at()) / (double) POPUP_MS;
            int idx = players.indexOf(p.name());
            if (t >= 1 || idx < 0) {
                it.remove();
                continue;
            }
            Point2D s = seat(idx, w, h);
            double y = s.getY() - CARD_H / 2.0 + 2 - 36 * t;   // 카드 위쪽 가장자리에서 떠오른다
            int a = (int) (255 * Math.min(1, (1 - t) * 2));
            drawOutlined(g, p.text(), Theme.HEADING.deriveFont(20f), Theme.alpha(p.color(), a), s.getX(), y, a);
        }
    }

    // 채팅 말풍선: 자리 카드 위에 잠깐 떠 있다가 사라진다
    private void drawBubbles(Graphics2D g, int w, int h, long now) {
        Iterator<Map.Entry<String, Bubble>> it = bubbles.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Bubble> e = it.next();
            long age = now - e.getValue().at();
            int idx = players.indexOf(e.getKey());
            if (age > BUBBLE_MS || idx < 0) {
                it.remove();
                continue;
            }
            int alpha = age > BUBBLE_MS - 400 ? (int) (255 * (BUBBLE_MS - age) / 400.0) : 255;
            Point2D s = seat(idx, w, h);
            drawBubble(g, e.getValue().text(), s.getX(), s.getY() - CARD_H / 2.0 - 8, alpha, w);
        }
    }

    private void drawBubble(Graphics2D g, String text, double cx, double bottom, int alpha, int w) {
        g.setFont(Theme.BODY_BOLD);
        FontMetrics fm = g.getFontMetrics();
        List<String> lines = wrap(text, fm, 170, 2);
        int lineH = fm.getHeight();
        int bw = 0;
        for (String l : lines) bw = Math.max(bw, fm.stringWidth(l));
        bw += 22;
        int bh = lines.size() * lineH + 12;
        double bx = Math.max(4, Math.min(w - bw - 4, cx - bw / 2.0));
        double by = bottom - bh - 8;

        Path2D tail = new Path2D.Double();
        tail.moveTo(cx - 8, by + bh - 1);
        tail.lineTo(cx, by + bh + 9);
        tail.lineTo(cx + 8, by + bh - 1);
        tail.closePath();

        g.setColor(Theme.alpha(Color.BLACK, alpha / 4));
        g.fill(new RoundRectangle2D.Double(bx + 2, by + 3, bw, bh, 16, 16));
        g.setColor(Theme.alpha(new Color(250, 250, 252), alpha));
        g.fill(new RoundRectangle2D.Double(bx, by, bw, bh, 16, 16));
        g.fill(tail);
        g.setColor(Theme.alpha(new Color(30, 32, 40), alpha));
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(lines.get(i), (float) (bx + 11), (float) (by + 6 + fm.getAscent() + i * lineH));
        }
    }

    // 글자 폭 기준으로 줄을 나누고, 넘치면 마지막 줄 끝을 …으로 줄인다
    private static List<String> wrap(String text, FontMetrics fm, int maxW, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (fm.stringWidth(cur.toString() + c) > maxW) {
                lines.add(cur.toString());
                cur.setLength(0);
                if (lines.size() == maxLines) break;
            }
            cur.append(c);
        }
        if (lines.size() < maxLines && cur.length() > 0) {
            lines.add(cur.toString());
        } else if (lines.size() == maxLines) {
            String last = lines.get(maxLines - 1);
            lines.set(maxLines - 1, last.substring(0, Math.max(0, last.length() - 1)) + "…");
        }
        return lines;
    }

    private void drawWinner(Graphics2D g, double cx, double cy) {
        String text = winner + " 승리!";
        g.setFont(Theme.TITLE);
        int tw = g.getFontMetrics().stringWidth(text);
        double bw = Math.max(220, tw + 60), bh = 96;
        g.setColor(new Color(20, 20, 28, 220));
        g.fill(new RoundRectangle2D.Double(cx - bw / 2, cy - bh / 2, bw, bh, 24, 24));
        g.setColor(Theme.ACCENT);
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Double(cx - bw / 2, cy - bh / 2, bw, bh, 24, 24));
        g.setStroke(new BasicStroke(1f));
        Art.crown(g, cx, cy - 18, 40);
        drawCentered(g, text, Theme.TITLE, Theme.ACCENT, cx, cy + 32);
    }

    // 어두운 테두리를 두른 글자 (어떤 배경 위에서도 잘 보이게)
    private static void drawOutlined(Graphics2D g, String text, java.awt.Font font, Color color,
                                     double cx, double baseline, int alpha) {
        g.setFont(font);
        float x = (float) (cx - g.getFontMetrics().stringWidth(text) / 2.0);
        java.awt.Shape shape = font.createGlyphVector(g.getFontRenderContext(), text)
                .getOutline(x, (float) baseline);
        g.setColor(Theme.alpha(new Color(15, 15, 20), alpha));
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
        g.setStroke(new BasicStroke(1f));
        g.setColor(color);
        g.fill(shape);
    }

    private static void drawCentered(Graphics2D g, String text, java.awt.Font font, Color color, double cx, double baseline) {
        g.setFont(font);
        g.setColor(color);
        g.drawString(text, (float) (cx - g.getFontMetrics().stringWidth(text) / 2.0), (float) baseline);
    }
}

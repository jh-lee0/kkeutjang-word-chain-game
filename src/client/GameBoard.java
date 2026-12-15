package client;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * 게임판 그림. 위에는 제시어판과 타이머(타들어 가는 심지), 아래에는 참가자 카드 4장이 한 줄로 있다.
 * 차례인 사람의 카드 위로 폭탄이 넘어가고, 시간이 다 되면 그 카드에서 폭발한다.
 *
 * 게임 상태는 GameClient가 서버 메시지를 받을 때 setter로 넣어 주고,
 * 여기서는 그 상태를 1초에 30번 다시 그려 애니메이션을 만든다.
 */
public class GameBoard extends JComponent {
    private static final int MAX_SEATS = 4;
    private static final int PLATE_W = 600, PLATE_H = 92;
    private static final int CARD_W = 200, CARD_H = 168;
    private static final long EXPLOSION_MS = 1000;
    private static final long BUBBLE_MS = 3500;
    private static final long POPUP_MS = 1300;

    // 게임 상태
    private List<String> players = new ArrayList<>();
    private Map<String, Integer> hp = new HashMap<>();
    private String me = "";
    private final int maxHp;
    private final int timeLimit;
    private String currentTurn = "";
    private boolean running = false;
    private String winner = null;
    private int remaining;          // 서버가 마지막으로 알려 준 남은 초
    private long remainingAt;       // 그 값을 받은 시각 (타이머를 부드럽게 줄이는 데 씀)

    // 제시어판
    private String word = "대기 중";
    private boolean highlightLast = false;
    private String sub = "";
    private Color subColor = Theme.TEXT_MUTED;

    // 애니메이션 상태
    private double bombX = Double.NaN;
    private final double[] lift = new double[MAX_SEATS];   // 차례인 카드가 살짝 올라오는 정도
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
        setPreferredSize(new Dimension(1000, 430));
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

        drawPlate(g2, w, now);
        for (int i = 0; i < MAX_SEATS; i++) {
            drawCard(g2, i, w, h);
        }
        drawBomb(g2, w, h, now);
        if (ep < 1) drawExplosion(g2, w, h, ep);
        drawPopups(g2, w, h, now);
        drawBubbles(g2, w, h, now);
        if (winner != null) drawWinner(g2, w, h);
        g2.dispose();
    }

    private int cardTop(int h) {
        return h - CARD_H - 8;
    }

    private double cardCenterX(int i, int w) {
        double gap = (w - MAX_SEATS * CARD_W) / (double) (MAX_SEATS + 1);
        return gap + CARD_W / 2.0 + i * (CARD_W + gap);
    }

    // 제시어판 + 타이머 막대 + 차례 안내
    private void drawPlate(Graphics2D g, int w, long now) {
        int px = (w - PLATE_W) / 2, py = 12;
        RoundRectangle2D plate = new RoundRectangle2D.Double(px, py, PLATE_W, PLATE_H, 28, 28);
        shadow(g, plate);
        g.setColor(Theme.SURFACE);
        g.fill(plate);
        g.setStroke(new BasicStroke(4f));
        g.setColor(running ? Theme.PRIMARY : Theme.BORDER);
        g.draw(new RoundRectangle2D.Double(px + 2, py + 2, PLATE_W - 4, PLATE_H - 4, 26, 26));
        g.setStroke(new BasicStroke(1f));

        // 왼쪽 위 작은 머리표
        g.setColor(running ? Theme.PRIMARY : Theme.TEXT_MUTED);
        g.fill(new RoundRectangle2D.Double(px + 18, py - 10, 64, 22, 12, 12));
        drawCentered(g, "제시어", Theme.SMALL, Color.WHITE, px + 50, py + 5);

        g.setFont(Theme.WORD.deriveFont(42f));
        FontMetrics fm = g.getFontMetrics();
        int textW = fm.stringWidth(word);
        int tx = (w - textW) / 2, ty = py + (PLATE_H + fm.getAscent() - fm.getDescent()) / 2;
        if (highlightLast && word.length() > 1) {
            String head = word.substring(0, word.length() - 1);
            g.setColor(Theme.TEXT);
            g.drawString(head, tx, ty);
            g.setColor(Theme.PRIMARY);
            g.drawString(word.substring(word.length() - 1), tx + fm.stringWidth(head), ty);
        } else {
            g.setColor(Theme.TEXT);
            g.drawString(word, tx, ty);
        }

        // 타이머 막대: 줄어드는 막대 끝을 불꽃이 따라간다
        int bx = px + 20, by = py + PLATE_H + 14, bw = PLATE_W - 40, bh = 12;
        g.setColor(new Color(0, 0, 0, 25));
        g.fill(new RoundRectangle2D.Double(bx, by, bw, bh, bh, bh));
        if (running) {
            double ratio = timeRatio(now);
            Color c = ratio > 0.5 ? Theme.SUCCESS : ratio > 0.25 ? Theme.ACCENT : Theme.DANGER;
            double fillW = Math.max(bh, bw * ratio);
            g.setPaint(new GradientPaint(bx, 0, Theme.brighter(c), bx + bw, 0, c));
            g.fill(new RoundRectangle2D.Double(bx, by, fillW, bh, bh, bh));
            double flicker = 1 + 0.12 * Math.sin(now / 50.0);
            Images.draw(g, "fire", bx + fillW, by + bh / 2.0 - 8, (int) (30 * flicker) / 2 * 2);
        }

        if (winner != null) return; // 게임이 끝나면 아래 승리 띠가 안내를 대신한다
        g.setFont(Theme.HEADING);
        fm = g.getFontMetrics();
        g.setColor(subColor);
        g.drawString(sub, (w - fm.stringWidth(sub)) / 2, by + bh + 26);
    }

    private double timeRatio(long now) {
        double elapsed = (now - remainingAt) / 1000.0;
        double left = Math.max(remaining - 1, remaining - elapsed);
        return Math.max(0, Math.min(1, left / timeLimit));
    }

    private void drawCard(Graphics2D g, int i, int w, int h) {
        double cx = cardCenterX(i, w);
        boolean filled = i < players.size();
        String name = filled ? players.get(i) : "";
        boolean turn = filled && running && name.equals(currentTurn);

        // 차례인 카드는 위로 살짝 떠오른다
        lift[i] += ((turn ? 14 : 0) - lift[i]) * 0.2;
        double x = cx - CARD_W / 2.0, y = cardTop(h) - lift[i];
        RoundRectangle2D card = new RoundRectangle2D.Double(x, y, CARD_W, CARD_H, 22, 22);

        if (!filled) {
            g.setColor(new Color(255, 255, 255, 110));
            g.fill(card);
            g.setColor(Theme.BORDER);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{7f, 6f}, 0f));
            g.draw(card);
            g.setStroke(new BasicStroke(1f));
            drawCentered(g, "빈 자리", Theme.HEADING, Theme.TEXT_MUTED, cx, y + CARD_H / 2.0 + 6);
            return;
        }

        int life = hp.getOrDefault(name, maxHp);
        boolean out = life <= 0;
        Color seatColor = out ? new Color(170, 174, 186) : Theme.SEAT_COLORS[i];

        shadow(g, card);
        g.setColor(out ? new Color(236, 238, 242) : Theme.SURFACE);
        g.fill(card);
        // 위쪽 색 띠
        Shape oldClip = g.getClip();
        g.clip(card);
        g.setPaint(new GradientPaint(0, (float) y, Theme.brighter(seatColor), 0, (float) (y + 46), seatColor));
        g.fillRect((int) x, (int) y, CARD_W, 46);
        g.setClip(oldClip);
        g.setStroke(new BasicStroke(turn ? 4f : 1.5f));
        g.setColor(turn ? Theme.PRIMARY : Theme.BORDER);
        g.draw(card);
        g.setStroke(new BasicStroke(1f));

        // 얼굴: 띠에 걸친 흰 원 안에 동물
        double ay = y + 50;
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(cx - 36, ay - 36, 72, 72));
        g.setColor(seatColor);
        g.setStroke(new BasicStroke(3f));
        g.draw(new Ellipse2D.Double(cx - 36, ay - 36, 72, 72));
        g.setStroke(new BasicStroke(1f));
        Composite oc = g.getComposite();
        if (out) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
        Images.draw(g, Images.avatarFor(players, name), cx, ay, 54);
        g.setComposite(oc);
        if (name.equals(winner)) Images.draw(g, "crown", cx, ay - 44, 36);

        if (i == 0) tag(g, "방장", new Color(255, 255, 255, 230), Theme.PRIMARY_DARK, x + 10, y + 10);
        if (name.equals(me)) tag(g, "나", new Color(255, 255, 255, 230), Theme.INFO, x + CARD_W - 32, y + 10);

        drawCentered(g, name, Theme.HEADING, out ? Theme.TEXT_MUTED : Theme.TEXT, cx, y + 114);

        if (out) {
            g.setColor(Theme.DANGER);
            g.fill(new RoundRectangle2D.Double(cx - 34, y + 128, 68, 26, 13, 13));
            drawCentered(g, "탈락", Theme.BODY_BOLD, Color.WHITE, cx, y + 146);
        } else {
            int size = 22, gap = 4;
            double total = maxHp * size + (maxHp - 1) * gap;
            double hx = cx - total / 2 + size / 2.0;
            for (int k = 0; k < maxHp; k++) {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, k < life ? 1f : 0.2f));
                Images.draw(g, "heart", hx + k * (size + gap), y + 141, size);
            }
            g.setComposite(oc);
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

    // 폭탄: 차례인 사람 카드 왼쪽 위에 붙어 있고, 차례가 바뀌면 옆 카드로 포물선을 그리며 넘어간다
    private void drawBomb(Graphics2D g, int w, int h, long now) {
        if (winner != null) return;
        int idx = running ? players.indexOf(currentTurn) : -1;
        double tx = idx >= 0 ? cardCenterX(idx, w) - CARD_W / 2.0 - 6 : w / 2.0; // 카드 왼쪽 모서리 바깥
        if (Double.isNaN(bombX)) bombX = tx;
        bombX += (tx - bombX) * 0.16;
        boolean exploding = explodeName != null && now - explodeAt < EXPLOSION_MS * 0.5;
        if (exploding) return;

        double ty;
        int size;
        if (idx >= 0) {
            double arc = Math.min(50, Math.abs(tx - bombX) * 0.3);
            ty = cardTop(h) - lift[idx] - 14 - arc + Math.sin(now / 200.0) * 3;
            size = 64;
        } else {
            ty = (cardTop(h) + 150) / 2.0 + Math.sin(now / 300.0) * 4; // 대기 중에는 가운데에서 둥둥
            size = 58;
        }
        boolean danger = running && remaining * 3 <= timeLimit;
        double shake = danger ? Math.sin(now / 25.0) * 3 : 0;
        if (danger) {
            double pulse = 0.5 + 0.5 * Math.sin(now / 90.0);
            g.setColor(Theme.alpha(Theme.DANGER, (int) (90 * pulse)));
            g.fill(new Ellipse2D.Double(bombX - 42, ty - 42, 84, 84));
        }
        Images.draw(g, "bomb", bombX + shake, ty, size);
        if (running) {
            g.setColor(danger ? Theme.DANGER : Theme.TEXT);
            g.fill(new Ellipse2D.Double(bombX + 12, ty + 6, 28, 28));
            drawCentered(g, String.valueOf(remaining), Theme.BODY_BOLD, Color.WHITE, bombX + 26, ty + 25);
        }
    }

    private void drawExplosion(Graphics2D g, int w, int h, double ep) {
        int idx = players.indexOf(explodeName);
        if (idx < 0) return;
        double cx = cardCenterX(idx, w), cy = cardTop(h) + CARD_H / 2.0 - 20;
        Composite oc = g.getComposite();
        g.setColor(Theme.alpha(Theme.PRIMARY, (int) (160 * (1 - ep))));
        g.setStroke(new BasicStroke(6f));
        double r = 40 + 160 * ep;
        g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setStroke(new BasicStroke(1f));
        if (ep < 0.8) {
            int size = (int) (70 + 150 * Math.min(1, ep * 3)) / 10 * 10; // 10px 단위로 맞춰 줄인 그림을 재사용
            float a = (float) Math.min(1, (0.8 - ep) * 3);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
            Images.draw(g, "boom", cx, cy, size);
            g.setComposite(oc);
            drawOutlined(g, "펑!", Theme.WORD.deriveFont(44f), Color.WHITE, cx, cy + 16, (int) (255 * a));
        }
    }

    // 카드 위로 떠오르며 사라지는 글자 (정답, 아이템, 체력 변화)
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
            double y = cardTop(h) - lift[idx] - 8 - 40 * t;   // 카드 위쪽에서 떠오른다
            int a = (int) (255 * Math.min(1, (1 - t) * 2));
            drawOutlined(g, p.text(), Theme.HEADING.deriveFont(22f), Theme.alpha(p.color(), a), cardCenterX(idx, w), y, a);
        }
    }

    // 채팅 말풍선: 카드 위에 잠깐 떠 있다가 사라진다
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
            drawBubble(g, e.getValue().text(), cardCenterX(idx, w) + 30, cardTop(h) - lift[idx] - 6, alpha, w);
        }
    }

    private void drawBubble(Graphics2D g, String text, double cx, double bottom, int alpha, int w) {
        g.setFont(Theme.BODY_BOLD);
        FontMetrics fm = g.getFontMetrics();
        List<String> lines = wrap(text, fm, 180, 2);
        int lineH = fm.getHeight();
        int bw = 0;
        for (String l : lines) bw = Math.max(bw, fm.stringWidth(l));
        bw += 24;
        int bh = lines.size() * lineH + 14;
        double bx = Math.max(4, Math.min(w - bw - 4, cx - bw / 2.0));
        double by = bottom - bh - 10;

        Path2D tail = new Path2D.Double();
        tail.moveTo(cx - 8, by + bh - 1);
        tail.lineTo(cx - 2, by + bh + 10);
        tail.lineTo(cx + 8, by + bh - 1);
        tail.closePath();

        RoundRectangle2D body = new RoundRectangle2D.Double(bx, by, bw, bh, 18, 18);
        g.setColor(Theme.alpha(new Color(40, 50, 80), alpha / 5));
        g.fill(new RoundRectangle2D.Double(bx + 2, by + 3, bw, bh, 18, 18));
        g.setColor(Theme.alpha(Color.WHITE, alpha));
        g.fill(body);
        g.fill(tail);
        g.setColor(Theme.alpha(Theme.PRIMARY, alpha));
        g.setStroke(new BasicStroke(2f));
        g.draw(body);
        g.setStroke(new BasicStroke(1f));
        g.setColor(Theme.alpha(Theme.TEXT, alpha));
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(lines.get(i), (float) (bx + 12), (float) (by + 7 + fm.getAscent() + i * lineH));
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

    private void drawWinner(Graphics2D g, int w, int h) {
        String text = winner + " 승리!";
        g.setFont(Theme.TITLE);
        int tw = g.getFontMetrics().stringWidth(text);
        double bw = Math.max(260, tw + 120), bh = 74;
        double bx = (w - bw) / 2, by = (cardTop(h) + 130) / 2.0 - bh / 2;
        RoundRectangle2D box = new RoundRectangle2D.Double(bx, by, bw, bh, 30, 30);
        shadow(g, box);
        g.setPaint(new GradientPaint(0, (float) by, new Color(255, 214, 102), 0, (float) (by + bh), new Color(255, 160, 40)));
        g.fill(box);
        Images.draw(g, "trophy", bx + 44, by + bh / 2, 46);
        drawOutlined(g, text, Theme.TITLE, Color.WHITE, bx + bw / 2 + 20, by + bh / 2 + 10, 255);
    }

    private static void shadow(Graphics2D g, RoundRectangle2D r) {
        g.setColor(new Color(40, 60, 110, 28));
        g.fill(new RoundRectangle2D.Double(r.getX() + 2, r.getY() + 5, r.getWidth(), r.getHeight(),
                r.getArcWidth(), r.getArcHeight()));
    }

    // 진한 테두리를 두른 글자 (어떤 배경 위에서도 잘 보이게)
    private static void drawOutlined(Graphics2D g, String text, Font font, Color color, double cx, double baseline, int alpha) {
        g.setFont(font);
        float x = (float) (cx - g.getFontMetrics().stringWidth(text) / 2.0);
        Shape shape = font.createGlyphVector(g.getFontRenderContext(), text).getOutline(x, (float) baseline);
        g.setColor(Theme.alpha(new Color(60, 40, 30), alpha));
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
        g.setStroke(new BasicStroke(1f));
        g.setColor(color);
        g.fill(shape);
    }

    private static void drawCentered(Graphics2D g, String text, Font font, Color color, double cx, double baseline) {
        g.setFont(font);
        g.setColor(color);
        g.drawString(text, (float) (cx - g.getFontMetrics().stringWidth(text) / 2.0), (float) baseline);
    }
}

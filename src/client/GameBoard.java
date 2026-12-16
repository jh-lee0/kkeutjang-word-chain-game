package client;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * 게임판 그림 (도트). 밤 마을 무대 위에 참가자 캐릭터 4명이 서 있고, 위에는 제시어판과 타이머가 있다.
 *
 * 캐릭터 동작
 * - 평소에는 정면을 보고 서 있다.
 * - 차례가 오면 앞사람이 던진 폭탄이 포물선을 그리며 날아오고, 받은 사람은 머리 위로 폭탄을 든다.
 * - 남은 시간이 줄수록 표정이 평온 → 초조(땀) → 패닉(눈이 커지고 몸이 떨림)으로 바뀐다.
 * - 시간이 다 되면 폭발하고 잠시 그을린 모습이 된다. 체력이 0이면 유령, 이기면 만세.
 *
 * 게임 상태는 GameClient가 서버 메시지를 받을 때 setter로 넣어 주고,
 * 여기서는 그 상태를 1초에 30번 다시 그려 애니메이션을 만든다.
 */
public class GameBoard extends JComponent {
    private static final int MAX_SEATS = 4;
    private static final int SLOT_W = 200;
    private static final int PLATE_W = 560, PLATE_H = 78;
    private static final long FLIGHT_MS = 550;      // 폭탄이 날아가는 시간
    private static final long BOOM_FRAME_MS = 170;  // 폭발 그림 한 장이 보이는 시간
    private static final long BURNT_MS = 1800;      // 폭발 후 그을린 모습으로 있는 시간
    private static final long BUBBLE_MS = 3500;
    private static final long POPUP_MS = 1300;

    // 게임 상태
    private List<String> players = new ArrayList<>();
    private Map<String, Integer> characters = new HashMap<>(); // 이름 → 캐릭터 번호 (각자 메인 화면에서 고름)
    private Set<String> ready = new HashSet<>();               // 대기 중 [준비]를 누른 참가자
    private Map<String, Integer> hp = new HashMap<>();
    private String me = "";
    private final int maxHp;
    private final int timeLimit;
    private String currentTurn = "";
    private boolean running = false;
    private String winner = null;
    private String hint = null;   // 탐지기 결과 단어
    private long hintAt;
    private int remaining;          // 서버가 마지막으로 알려 준 남은 초
    private long remainingAt;       // 그 값을 받은 시각 (타이머를 부드럽게 줄이는 데 씀)

    // 제시어판
    private String word = "대기 중";
    private boolean highlightLast = false;
    private String sub = "";
    private Color subColor = Theme.TEXT_MUTED;

    // 애니메이션 상태
    private int flightFrom = -1;     // 폭탄을 던진 자리 (-1이면 하늘에서 떨어짐)
    private long flightStart = 0;
    private String explodeName = null;
    private long explodeAt = 0;
    private final Map<String, Long> burntUntil = new HashMap<>();
    private final Map<String, Bubble> bubbles = new HashMap<>();
    private final List<Popup> popups = new ArrayList<>();
    private final Timer frameTimer = new Timer(33, e -> repaint()); // 약 30fps

    private record Bubble(String text, long at) {}
    private record Popup(String name, String text, Color color, long at) {}

    public GameBoard(int timeLimit, int maxHp) {
        this.timeLimit = timeLimit;
        this.maxHp = maxHp;
        this.remaining = timeLimit;
        setPreferredSize(new Dimension(1000, 440));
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

    public void setPlayers(List<String> players, Map<String, Integer> characters, Map<String, Integer> hp, String me) {
        this.players = new ArrayList<>(players);
        this.characters = new HashMap<>(characters);
        this.hp = new HashMap<>(hp);
        this.me = me;
    }

    public void setReady(Set<String> ready) {
        this.ready = new HashSet<>(ready);
    }

    // 차례가 바뀌면 앞사람 자리에서 새 사람 자리로 폭탄을 던진다
    public void setState(String currentTurn, boolean running) {
        long now = System.currentTimeMillis();
        if (running && !currentTurn.equals(this.currentTurn)) {
            boolean justExploded = explodeName != null && now - explodeAt < 400;
            if (!this.running || justExploded) {
                flightFrom = -1;                                // 첫 턴이나 폭발 직후에는 하늘에서 새 폭탄이 떨어진다
                flightStart = justExploded ? explodeAt + 700 : now;
            } else {
                flightFrom = players.indexOf(this.currentTurn);
                flightStart = now;
            }
        }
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

    // 탐지기로 찾은 단어. 내 차례가 끝날 때까지 제시어판 왼쪽에 크게 보여 준다 (null이면 지움)
    public void setHint(String word) {
        hint = word;
        hintAt = System.currentTimeMillis();
    }

    public void setWinner(String winner) {
        this.winner = winner;
        this.running = false;
    }

    public void explode(String name) {
        explodeName = name;
        explodeAt = System.currentTimeMillis();
        burntUntil.put(name, explodeAt + BURNT_MS);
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
        int scale = h >= 370 ? 4 : 3;                                  // 캐릭터 배율
        int bgScale = Math.max(scale, (int) Math.ceil(h / 112.0));     // 배경은 판 전체를 덮는 배율

        // 폭발 직후 잠깐 화면을 흔든다 (도트 느낌이 나게 scale 단위로)
        if (explodeName != null && now - explodeAt < 350) {
            int power = (int) (2 * (1 - (now - explodeAt) / 350.0)) + 1;
            g2.translate(((now / 40) % 2 == 0 ? 1 : -1) * power * scale, ((now / 60) % 2 == 0 ? 1 : -1) * power * 2);
        }

        Images.drawBackground(g2, "stage", w, h, bgScale);
        drawPlate(g2, w, now);
        drawHint(g2, w, now);
        int ground = h - 20 * bgScale;   // 배경 그림의 땅(아래에서 20칸) 위치
        for (int i = 0; i < MAX_SEATS; i++) {
            drawSeat(g2, i, w, ground, scale, now);
        }
        drawBomb(g2, w, ground, scale, now);
        drawExplosion(g2, w, ground, scale, now);
        // 승리 띠는 말풍선과 팝업보다 먼저 그린다. 나중에 그리면 승자의 말풍선이 띠에 가려진다
        if (winner != null) drawWinner(g2, w, ground, scale);
        drawPopups(g2, w, ground, scale, now);
        drawBubbles(g2, w, ground, scale, now);
        g2.dispose();
    }

    // 제시어판 왼쪽 빈자리에 탐지기 결과를 크게. 처음 0.8초는 테두리가 깜빡여 눈에 띄게 한다
    private void drawHint(Graphics2D g, int w, long now) {
        if (hint == null) return;
        int px = (w - PLATE_W) / 2;
        int boxW = Math.min(190, px - 16), boxH = PLATE_H + 24;
        int bx = px - 12 - boxW, by = 10;
        if (boxW < 100) return; // 창이 너무 좁으면 그리지 않는다 (아래 안내 글로 대신)
        boolean blink = now - hintAt < 800 && (now / 120) % 2 == 0;
        Theme.pixelBox(g, bx, by, boxW, boxH, blink ? Theme.INFO : Theme.SURFACE, false);

        drawCentered(g, "탐지기 힌트", Theme.SMALL, Theme.INFO, bx + boxW / 2.0, by + 24);
        Font font = Theme.WORD.deriveFont(32f);
        while (g.getFontMetrics(font).stringWidth(hint) > boxW - 20 && font.getSize() > 12) {
            font = font.deriveFont(font.getSize2D() - 2); // 긴 단어는 글자를 줄여서 상자 안에 넣는다
        }
        drawOutlined(g, hint, font, Theme.ACCENT, bx + boxW / 2.0, by + boxH / 2.0 + 14, 255);
    }

    private double slotX(int i, int w) {
        double gap = (w - MAX_SEATS * SLOT_W) / (double) (MAX_SEATS + 1);
        return gap + SLOT_W / 2.0 + i * (SLOT_W + gap);
    }

    // 캐릭터 그림(24x30)의 왼쪽 위 y. 발 밑 외곽선이 땅에 닿게 한다
    private int spriteTop(int ground, int scale) {
        return ground - 29 * scale;
    }

    // 제시어판 + 타이머(타들어 가는 심지) + 차례 안내
    private void drawPlate(Graphics2D g, int w, long now) {
        int px = (w - PLATE_W) / 2, py = 10;
        Theme.pixelBox(g, px, py, PLATE_W, PLATE_H, Theme.SURFACE, false);
        if (running) {
            g.setColor(Theme.PRIMARY);
            g.fillRect(px, py, PLATE_W, 3);
            g.fillRect(px, py + PLATE_H - 3, PLATE_W, 3);
            g.fillRect(px, py, 3, PLATE_H);
            g.fillRect(px + PLATE_W - 3, py, 3, PLATE_H);
        }

        g.setFont(Theme.WORD);
        FontMetrics fm = g.getFontMetrics();
        int textW = fm.stringWidth(word);
        int tx = (w - textW) / 2, ty = py + (PLATE_H + fm.getAscent() - fm.getDescent()) / 2;
        g.setColor(Theme.BORDER);
        g.drawString(word, tx + 3, ty + 3);
        if (highlightLast && word.length() > 1) {
            String head = word.substring(0, word.length() - 1);
            g.setColor(Theme.TEXT);
            g.drawString(head, tx, ty);
            g.setColor(Theme.ACCENT);
            g.drawString(word.substring(word.length() - 1), tx + fm.stringWidth(head), ty);
        } else {
            g.setColor(Theme.TEXT);
            g.drawString(word, tx, ty);
        }

        // 심지: 4px 칸 단위로 줄어들고, 끝에 불똥이 튄다
        int bx = px + 12, by = py + PLATE_H + 12, bw = PLATE_W - 24, bh = 8;
        g.setColor(Theme.BORDER);
        g.fillRect(bx - 3, by - 3, bw + 6, bh + 6);
        g.setColor(new Color(60, 50, 60));
        g.fillRect(bx, by, bw, bh);
        if (running) {
            double ratio = timeRatio(now);
            int fillW = (int) (bw * ratio) / 4 * 4;
            g.setColor(ratio > 0.5 ? new Color(214, 176, 120) : ratio > 0.25 ? Theme.ACCENT : Theme.DANGER);
            g.fillRect(bx, by, fillW, bh);
            Images.draw(g, (now / 120) % 2 == 0 ? "spark0" : "spark1", bx + fillW, by + bh / 2.0, 4);
        }

        if (winner != null) return; // 게임이 끝나면 승리 띠가 안내를 대신한다
        g.setFont(Theme.BODY);
        fm = g.getFontMetrics();
        int sx = (w - fm.stringWidth(sub)) / 2, sy = by + bh + 28;
        g.setColor(Theme.BORDER);
        g.drawString(sub, sx + 2, sy + 2);
        g.setColor(subColor);
        g.drawString(sub, sx, sy);
    }

    private double timeRatio(long now) {
        double elapsed = (now - remainingAt) / 1000.0;
        double left = Math.max(remaining - 1, remaining - elapsed);
        return Math.max(0, Math.min(1, left / timeLimit));
    }

    // 폭탄이 아직 날아가는 중인지 (받는 사람은 날아오는 동안 빈손)
    private boolean bombInFlight(long now) {
        return running && now - flightStart < FLIGHT_MS;
    }

    // 지금 그릴 캐릭터 자세
    private String pose(String name, long now) {
        if (name.equals(winner)) return "win";
        Long burnt = burntUntil.get(name);
        if (burnt != null && now < burnt) return "burnt";
        if (running && name.equals(currentTurn) && !bombInFlight(now)) {
            double ratio = timeRatio(now);
            if (ratio > 0.55) return "hold";
            if (ratio > 0.25) return "nervous";
            return "panic";
        }
        return "idle";
    }

    private void drawSeat(Graphics2D g, int i, int w, int ground, int scale, long now) {
        double cx = slotX(i, w);
        int plateW = 140, plateH = 28, plateY = ground + 10;

        if (i >= players.size()) {
            Composite oc = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.18f));
            Images.drawAt(g, "char" + i + "_idle", cx - 12 * scale, spriteTop(ground, scale), scale);
            g.setComposite(oc);
            Theme.pixelBox(g, (int) (cx - plateW / 2.0), plateY, plateW, plateH, Theme.SURFACE_LIGHT, false);
            drawCentered(g, "빈 자리", Theme.BODY, Theme.TEXT_MUTED, cx, plateY + 19);
            return;
        }

        String name = players.get(i);
        int life = hp.getOrDefault(name, maxHp);
        boolean out = life <= 0;
        int top = spriteTop(ground, scale);

        if (out) {
            // 탈락: 반투명 유령이 둥둥 떠 있다
            Composite oc = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
            int bob = (int) (Math.sin(now / 300.0 + i) * 2) * scale;
            Images.drawAt(g, "ghost", cx - 10 * scale, top + 6 * scale + bob, scale);
            g.setComposite(oc);
        } else {
            String pose = pose(name, now);
            int shake = pose.equals("panic") ? ((now / 50) % 2 == 0 ? scale : -scale) : 0;
            int hop = pose.equals("win") ? (int) Math.abs(Math.sin(now / 160.0) * 3) * scale : 0;
            int character = characters.getOrDefault(name, i % 4);
            Images.drawAt(g, "char" + character + "_" + pose, cx - 12 * scale + shake, top - hop, scale);
            if (name.equals(winner)) Images.draw(g, "crown", cx, top - hop - 2 * scale, scale);
        }

        // 내 캐릭터 머리 위 화살표
        if (name.equals(me) && !name.equals(winner) && !(running && name.equals(currentTurn))) {
            int ay = top - 8 * scale + (int) (Math.sin(now / 200.0) * 2) * 2;
            g.setColor(Theme.INFO);
            for (int r = 0; r < 4; r++) {
                g.fillRect((int) cx - (4 - r) * 3, ay + r * 3, (4 - r) * 6, 3);
            }
        }

        // 이름표 + 체력
        Color plateColor = running && name.equals(currentTurn) ? Theme.PRIMARY_DARK : Theme.SURFACE;
        Theme.pixelBox(g, (int) (cx - plateW / 2.0), plateY, plateW, plateH, plateColor, false);
        drawCentered(g, name, Theme.BODY, out ? Theme.TEXT_MUTED : Theme.TEXT, cx, plateY + 19);
        if (i == 0) {
            Theme.pixelBox(g, (int) (cx - plateW / 2.0) - 10, plateY - 20, 48, 22, Theme.ACCENT, false);
            drawCentered(g, "방장", Theme.SMALL, Theme.BORDER, cx - plateW / 2.0 + 14, plateY - 4);
        } else if (!running && ready.contains(name)) {
            // 대기 중에 준비한 참가자는 이름표 오른쪽 위에 초록 "준비" 표
            Theme.pixelBox(g, (int) (cx + plateW / 2.0) - 38, plateY - 20, 48, 22, Theme.SUCCESS, false);
            drawCentered(g, "준비", Theme.SMALL, Theme.BORDER, cx + plateW / 2.0 - 14, plateY - 4);
        }
        int hs = 3, hw = 9 * hs, gap = 4;
        double total = maxHp * hw + (maxHp - 1) * gap;
        double hx = cx - total / 2;
        for (int k = 0; k < maxHp; k++) {
            Images.drawAt(g, k < life ? "heart" : "heart_empty", hx + k * (hw + gap), plateY + plateH + 6, hs);
        }
    }

    // 폭탄 위치: 든 사람 머리 위, 날아가는 중이면 포물선 위
    private void drawBomb(Graphics2D g, int w, int ground, int scale, long now) {
        if (!running || winner != null) return;
        int idx = players.indexOf(currentTurn);
        if (idx < 0) return;
        int bombScale = 3;
        double holdY = spriteTop(ground, scale) + 2 * scale - 8 * bombScale;  // 들어 올린 두 손 사이
        double tx = slotX(idx, w), ty = holdY;
        double x = tx, y = ty;

        double t = (now - flightStart) / (double) FLIGHT_MS;
        if (t < 0) return;                       // 폭발 직후 잠깐은 폭탄 없음
        if (t < 1) {
            double sx = flightFrom >= 0 ? slotX(flightFrom, w) : tx;
            double sy = flightFrom >= 0 ? holdY : -40;
            x = sx + (tx - sx) * t;
            y = sy + (ty - sy) * t - (flightFrom >= 0 ? Math.sin(Math.PI * t) * 110 : 0);
        } else if (pose(currentTurn, now).equals("panic")) {
            x += (now / 50) % 2 == 0 ? scale : -scale;   // 손이 떨리는 만큼 폭탄도 흔들린다
        }

        Images.draw(g, "bomb", x, y, bombScale);
        // 심지 끝(그림 오른쪽 위)에서 불똥
        Images.draw(g, (now / 110) % 2 == 0 ? "spark0" : "spark1",
                x + 6.5 * bombScale, y - 7 * bombScale, 3);
        if (t >= 1) {
            String sec = String.valueOf(remaining);
            boolean danger = remaining * 3 <= timeLimit;
            drawOutlined(g, sec, Theme.TITLE, danger ? Theme.DANGER : Theme.ACCENT, x + 40, y + 12, 255);
        }
    }

    // 폭발: 4장짜리 도트 그림을 차례로 보여 준다
    private void drawExplosion(Graphics2D g, int w, int ground, int scale, long now) {
        if (explodeName == null) return;
        int frame = (int) ((now - explodeAt) / BOOM_FRAME_MS);
        int idx = players.indexOf(explodeName);
        if (frame > 3 || idx < 0) return;
        double cy = spriteTop(ground, scale) + 8 * scale;
        Images.draw(g, "boom" + frame, slotX(idx, w), cy, scale + 1);
        if (frame < 3) drawOutlined(g, "펑!", Theme.WORD, Color.WHITE, slotX(idx, w), cy + 16, 255);
    }

    // 머리 위로 떠오르며 사라지는 글자 (정답, 아이템, 체력 변화)
    private void drawPopups(Graphics2D g, int w, int ground, int scale, long now) {
        popups.removeIf(p -> now - p.at() >= POPUP_MS || !players.contains(p.name()));
        Map<String, Integer> stacked = new HashMap<>(); // 같은 사람 머리 위에 이미 뜬 글자 수
        for (Popup p : popups) {
            double t = (now - p.at()) / (double) POPUP_MS;
            int idx = players.indexOf(p.name());
            int row = stacked.merge(p.name(), 1, Integer::sum) - 1; // 먼저 뜬 글자가 있으면 한 줄 위에 띄워 겹치지 않게
            int y = (int) (spriteTop(ground, scale) + 40 - 50 * t - row * 34) / 3 * 3;  // 3px 단위로 올라가 도트 느낌
            int a = (int) (255 * Math.min(1, (1 - t) * 2));
            drawOutlined(g, p.text(), Theme.TITLE, Theme.alpha(p.color(), a), slotX(idx, w), y, a);
        }
    }

    // 채팅 말풍선: 머리 위 오른쪽에 잠깐 떠 있다가 사라진다
    private void drawBubbles(Graphics2D g, int w, int ground, int scale, long now) {
        Iterator<Map.Entry<String, Bubble>> it = bubbles.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Bubble> e = it.next();
            long age = now - e.getValue().at();
            int idx = players.indexOf(e.getKey());
            if (age > BUBBLE_MS || idx < 0) {
                it.remove();
                continue;
            }
            drawBubble(g, e.getValue().text(), slotX(idx, w) + 30, spriteTop(ground, scale) + 2 * scale, w);
        }
    }

    private void drawBubble(Graphics2D g, String text, double tailX, double bottom, int w) {
        g.setFont(Theme.BODY);
        FontMetrics fm = g.getFontMetrics();
        List<String> lines = wrap(text, fm, 170, 2);
        int lineH = fm.getHeight();
        int bw = 0;
        for (String l : lines) bw = Math.max(bw, fm.stringWidth(l));
        bw += 24;
        int bh = lines.size() * lineH + 16;
        int bx = (int) Math.max(4, Math.min(w - bw - 4, tailX - 16));
        int by = (int) bottom - bh - 12;

        Theme.pixelBox(g, bx, by, bw, bh, new Color(244, 244, 244), false);
        // 꼬리: 계단 모양 삼각형
        g.setColor(Theme.BORDER);
        g.fillRect((int) tailX - 3, by + bh - 3, 15, 6);
        g.fillRect((int) tailX - 3, by + bh + 3, 9, 6);
        g.fillRect((int) tailX - 3, by + bh + 9, 3, 3);
        g.setColor(new Color(244, 244, 244));
        g.fillRect((int) tailX, by + bh - 3, 9, 6);
        g.fillRect((int) tailX, by + bh + 3, 3, 6);
        g.setColor(Theme.BORDER);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(lines.get(i), bx + 12, by + 8 + fm.getAscent() + i * lineH);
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

    private void drawWinner(Graphics2D g, int w, int ground, int scale) {
        String text = winner + " 승리!";
        g.setFont(Theme.TITLE);
        int tw = g.getFontMetrics().stringWidth(text);
        int bw = Math.max(260, tw + 110), bh = 70;
        int bx = (w - bw) / 2, by = (PLATE_H + 30 + spriteTop(ground, scale)) / 2 - bh / 2;
        Theme.pixelBox(g, bx, by, bw, bh, Theme.PRIMARY, false);
        Images.draw(g, "trophy", bx + 42, by + bh / 2.0, 3);
        drawOutlined(g, text, Theme.TITLE, Color.WHITE, bx + bw / 2.0 + 22, by + bh / 2.0 + 9, 255);
    }

    // 진한 테두리를 두른 글자 (어떤 배경 위에서도 잘 보이게)
    private static void drawOutlined(Graphics2D g, String text, Font font, Color color, double cx, double baseline, int alpha) {
        g.setFont(font);
        float x = (float) (cx - g.getFontMetrics().stringWidth(text) / 2.0);
        Shape shape = font.createGlyphVector(g.getFontRenderContext(), text).getOutline(x, (float) baseline);
        g.setColor(Theme.alpha(Theme.BORDER, alpha));
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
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

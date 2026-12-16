package client;

import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;

/**
 * 효과음. 소리 파일 없이 옛날 게임기(8비트) 방식으로 파형을 직접 계산한다.
 * 네모파(펄스), 삼각파, 잡음 채널을 겹치고 음 높이를 미끄러뜨리거나 메아리를 넣어서 만든다.
 * 16비트 모노 22050Hz. 재생은 별도 스레드에서 해서 화면(EDT)이 멈추지 않게 한다.
 */
public final class Sound {
    private static final float RATE = 22050f;
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);
    private static final ScheduledExecutorService player = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "sound");
        t.setDaemon(true);
        return t;
    });

    // 펄스파 폭: 좁을수록 얇고 날카롭다
    private static final double THIN = 0.125, MID = 0.25, FULL = 0.5;

    private static final byte[] PRESS = pressSound();
    private static final byte[] LOGIN = loginSound();
    private static final byte[] DENY = denySound();
    private static final byte[] CORRECT = coin();
    private static final byte[] WRONG = wrongSound();
    private static final byte[] TICK = tickSound(false);
    private static final byte[] TICK_LAST = tickSound(true);
    private static final byte[] BOOM = explosion();
    private static final byte[] ITEM = powerUp();
    private static final byte[] MY_TURN = alert();
    private static final byte[] JOIN = doorChime();
    private static final byte[] LEAVE = leaveSound();
    private static final byte[] NEW_ROOM = newRoomSound();
    private static final byte[] WIN = fanfare();
    private static final byte[] THROW = whoosh();
    private static final byte[] GAME_START = readyGo();

    // 켜짐 여부와 크기(0~100)는 설정 파일에서 읽어 오고, 바꾸면 저장한다
    private static volatile boolean enabled = Settings.getBoolean(Settings.SFX_ON, true);
    private static volatile int volume = Settings.getInt(Settings.SFX_VOLUME, 80);

    private Sound() {}

    /** 버튼을 누르는 순간 메뉴 선택음 "띠딩" */
    public static void press() { play(PRESS); }
    /** 키보드(Enter)로 버튼을 누른 경우 */
    public static void click() { play(PRESS); }
    /** 로그인 성공 */
    public static void login() { play(LOGIN); }
    public static void deny() { play(DENY); }
    public static void correct() { play(CORRECT); }
    public static void wrong() { play(WRONG); }
    public static void tick(boolean last) { play(last ? TICK_LAST : TICK); }
    public static void boom() { play(BOOM); }
    public static void item() { play(ITEM); }
    public static void myTurn() { play(MY_TURN); }
    public static void myTurn(int delayMs) { play(MY_TURN, delayMs); }
    public static void join() { play(JOIN); }
    public static void leave() { play(LEAVE); }
    public static void newRoom() { play(NEW_ROOM); }
    public static void win() { play(WIN); }
    public static void throwBomb() { play(THROW); }
    public static void gameStart() { play(GAME_START); }

    public static boolean isEnabled() { return enabled; }
    public static void setEnabled(boolean on) {
        enabled = on;
        Settings.set(Settings.SFX_ON, on);
    }

    public static int getVolume() { return volume; }
    public static void setVolume(int percent) {
        volume = Math.max(0, Math.min(100, percent));
        Settings.set(Settings.SFX_VOLUME, volume);
    }

    // 0~100 크기를 소리 장치의 데시벨 값으로 바꿔 적용한다 (사람 귀는 로그 단위로 크기를 느낀다)
    static void applyVolume(Clip clip, int percent) {
        if (!clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) return;
        FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
        float db = percent <= 0 ? gain.getMinimum() : (float) (20 * Math.log10(percent / 100.0));
        gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
    }

    private static void play(byte[] data) { play(data, 0); }

    private static void play(byte[] data, int delayMs) {
        if (!enabled) return;
        player.schedule(() -> {
            if (!enabled) return;
            Clip clip = null;
            try {
                clip = AudioSystem.getClip();
                clip.open(FORMAT, data, 0, data.length);
                applyVolume(clip, volume);
                Clip opened = clip;
                clip.addLineListener(e -> {
                    if (e.getType() == LineEvent.Type.STOP) opened.close();
                });
                clip.start();
            } catch (Exception e) {
                // 소리가 겹쳐 잠깐 재생 줄이 모자라거나 소리 장치가 없으면 이 소리만 건너뛴다.
                // 여기서 소리를 꺼 버리면 화면의 "소리 켬" 표시와 실제 상태가 달라진다
                if (clip != null) clip.close();
            }
        }, delayMs, TimeUnit.MILLISECONDS);
    }

    // ===== 효과음 설계 =====

    // 버튼 누름: 옛날 게임 메뉴에서 고를 때 나는 "띠딩"
    private static byte[] pressSound() {
        double[] b = buffer(90);
        pulse(b, 0, 35, note(81), note(81), THIN, 0.8, 0.3);
        pulse(b, 35, 50, note(88), note(88), THIN, 0.8, 2.5);
        echo(b, 30, 0.3, 1);
        return finish(b, 0.45);
    }

    // 로그인: 짧고 경쾌한 입장 팡파르 "따단 따다단!"
    private static byte[] loginSound() {
        double[] b = buffer(1300);
        int[][] melody = { {72, 0, 90}, {72, 110, 90}, {79, 240, 90}, {76, 350, 90}, {84, 460, 450} };
        for (int[] m : melody) {
            boolean longNote = m[2] > 200;
            pulse(b, m[1], m[2], note(m[0]), note(m[0]), MID, 0.8, longNote ? 1.4 : 0.4,
                    longNote ? 6 : 0, longNote ? 0.006 : 0);
            pulse(b, m[1], m[2], note(m[0] - 5), note(m[0] - 5), FULL, 0.3, longNote ? 1.4 : 0.4);
        }
        triangle(b, 0, 230, note(48), note(48), 0.7, 0.3);
        triangle(b, 240, 220, note(43), note(43), 0.7, 0.3);
        triangle(b, 460, 450, note(48), note(48), 0.8, 1.4);
        noise(b, 460, 40, 1, 1, 0.4, 2);
        echo(b, 110, 0.3, 2);
        return finish(b, 0.65);
    }

    // 못 누르는 버튼: 낮은 "부-북"
    private static byte[] denySound() {
        double[] b = buffer(240);
        pulse(b, 0, 80, note(43), note(41), FULL, 0.8, 0.5);
        pulse(b, 110, 120, note(43), note(38), FULL, 0.8, 1.5);
        noise(b, 0, 30, 6, 10, 0.3, 2);
        noise(b, 110, 30, 6, 10, 0.3, 2);
        return finish(b, 0.5);
    }

    // 정답: 동전 먹는 소리 "띠링~"
    private static byte[] coin() {
        double[] b = buffer(520);
        pulse(b, 0, 70, note(83), note(83), MID, 0.9, 0);
        pulse(b, 70, 380, note(88), note(88), MID, 0.9, 2.5, 6, 0.004);
        pulse(b, 70, 380, note(76), note(76), THIN, 0.35, 3);
        echo(b, 95, 0.35, 2);
        return finish(b, 0.6);
    }

    // 오답: 미끄러져 내려가는 "뿌우웅"
    private static byte[] wrongSound() {
        double[] b = buffer(520);
        pulse(b, 0, 420, 420, 110, FULL, 0.8, 1.2, 9, 0.03);
        pulse(b, 0, 420, 415, 108, MID, 0.5, 1.2);
        noise(b, 0, 60, 4, 12, 0.35, 2);
        triangle(b, 250, 250, note(36), note(31), 0.7, 2);
        return finish(b, 0.6);
    }

    // 3초부터 째깍. 마지막 1초는 더 높게 두 번
    private static byte[] tickSound(boolean last) {
        if (!last) {
            double[] b = buffer(80);
            noise(b, 0, 18, 1, 1, 0.6, 2);
            pulse(b, 0, 45, note(91), note(91), THIN, 0.6, 4);
            triangle(b, 0, 60, note(55), note(50), 0.6, 3);
            return finish(b, 0.5);
        }
        double[] b = buffer(220);
        for (int i = 0; i < 2; i++) {
            int at = i * 100;
            noise(b, at, 18, 1, 1, 0.6, 2);
            pulse(b, at, 70, note(96), note(96), MID, 0.7, 2);
            pulse(b, at, 70, note(84), note(84), THIN, 0.4, 2);
        }
        return finish(b, 0.6);
    }

    // 폭발: 번쩍하는 잡음 + 점점 낮아지는 우르르 + 쿵
    private static byte[] explosion() {
        double[] b = buffer(1300);
        noise(b, 0, 40, 1, 1, 0.9, 0.5);                       // 번쩍
        noise(b, 0, 1150, 2, 46, 1.0, 2.2);                     // 우르르
        triangle(b, 0, 700, 140, 28, 1.0, 1.5);                 // 쿵
        pulse(b, 0, 320, 260, 45, FULL, 0.55, 2);               // 찌그러진 낙하음
        noise(b, 380, 600, 30, 60, 0.35, 2.5);                  // 잔해 굴러가는 소리
        echo(b, 130, 0.3, 2);
        return finish(b, 0.95);
    }

    // 아이템: 쭉 올라가는 분산화음 + 반짝
    private static byte[] powerUp() {
        double[] b = buffer(720);
        int[] up = {72, 76, 79, 84, 88, 91, 96};
        for (int i = 0; i < up.length; i++) {
            pulse(b, i * 38, 60, note(up[i]), note(up[i]), MID, 0.8, 1.5);
        }
        int start = up.length * 38;
        for (int i = 0; i < 6; i++) {
            pulse(b, start + i * 40, 40, note(i % 2 == 0 ? 96 : 103), note(i % 2 == 0 ? 96 : 103),
                    THIN, 0.5 * (1 - i / 7.0), 2);
        }
        triangle(b, 0, 260, note(48), note(60), 0.6, 1);
        echo(b, 80, 0.35, 2);
        return finish(b, 0.6);
    }

    // 내 차례: "삐-삐 삐익!" 경보
    private static byte[] alert() {
        double[] b = buffer(460);
        pulse(b, 0, 70, note(81), note(81), FULL, 0.7, 0.5);
        pulse(b, 100, 70, note(81), note(81), FULL, 0.7, 0.5);
        pulse(b, 200, 200, note(88), note(88), MID, 0.8, 1.5, 7, 0.006);
        triangle(b, 0, 400, note(57), note(57), 0.6, 1.5);
        echo(b, 70, 0.25, 1);
        return finish(b, 0.55);
    }

    // 입장: 초인종 "띵~동~"
    private static byte[] doorChime() {
        double[] b = buffer(900);
        bell(b, 0, 340, note(88));
        bell(b, 260, 480, note(84));
        echo(b, 140, 0.35, 3);
        return finish(b, 0.55);
    }

    // 퇴장: 계단 내려가듯 "띠리리리"
    private static byte[] leaveSound() {
        double[] b = buffer(620);
        int[] down = {79, 76, 72, 67};
        for (int i = 0; i < down.length; i++) {
            boolean lastNote = i == down.length - 1;
            pulse(b, i * 85, lastNote ? 260 : 80, note(down[i]), lastNote ? note(down[i]) * 0.85 : note(down[i]),
                    MID, 0.75, lastNote ? 1.5 : 0.8);
        }
        triangle(b, 0, 500, note(55), note(43), 0.5, 1.5);
        echo(b, 90, 0.3, 2);
        return finish(b, 0.55);
    }

    // 새 방: 밝은 "따다단~"
    private static byte[] newRoomSound() {
        double[] b = buffer(640);
        int[] notes = {84, 88, 91};
        for (int i = 0; i < notes.length; i++) {
            pulse(b, i * 70, 70, note(notes[i]), note(notes[i]), MID, 0.75, 0.5);
        }
        pulse(b, 210, 300, note(96), note(96), MID, 0.8, 2, 6, 0.005);
        pulse(b, 210, 300, note(91), note(91), THIN, 0.35, 2);
        triangle(b, 0, 450, note(60), note(60), 0.5, 2);
        echo(b, 100, 0.3, 2);
        return finish(b, 0.55);
    }

    // 승리: 짧은 팡파르
    private static byte[] fanfare() {
        double[] b = buffer(1700);
        int[][] melody = { {67, 0, 110}, {72, 110, 110}, {76, 220, 110}, {79, 330, 220},
                           {76, 550, 110}, {79, 660, 600} };
        int[][] harmony = { {64, 0, 110}, {67, 110, 110}, {72, 220, 110}, {76, 330, 220},
                            {72, 550, 110}, {76, 660, 600} };
        for (int[] m : melody) {
            boolean longNote = m[2] > 300;
            pulse(b, m[1], m[2], note(m[0]), note(m[0]), MID, 0.8, longNote ? 1.2 : 0.4,
                    longNote ? 6 : 0, longNote ? 0.007 : 0);
        }
        for (int[] h : harmony) pulse(b, h[1], h[2], note(h[0]), note(h[0]), FULL, 0.35, 0.6);
        triangle(b, 0, 330, note(48), note(48), 0.7, 0.3);
        triangle(b, 330, 330, note(43), note(43), 0.7, 0.3);
        triangle(b, 660, 600, note(48), note(48), 0.7, 1.2);
        noise(b, 660, 40, 1, 1, 0.4, 2);
        echo(b, 120, 0.3, 2);
        return finish(b, 0.65);
    }

    // 폭탄 던지기: 바람 가르는 "휘익"
    private static byte[] whoosh() {
        double[] b = buffer(480);
        int n = len(420);
        Random random = new Random(11);
        double hold = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            double swell = Math.sin(Math.PI * Math.pow(t, 0.7));     // 커졌다가 작아진다
            int period = (int) (1 + 7 * Math.abs(t - 0.45) * 2);    // 가운데서 가장 쉭쉭
            if (i % Math.max(1, period) == 0) hold = random.nextDouble() * 2 - 1;
            b[i] += hold * steps(swell) * 0.55;
        }
        pulse(b, 0, 380, 260, 900, THIN, 0.25, 0.8);
        return finish(b, 0.5);
    }

    // 게임 시작: "삐 삐 삐 삐-익!"
    private static byte[] readyGo() {
        double[] b = buffer(1100);
        for (int i = 0; i < 3; i++) {
            pulse(b, i * 180, 90, note(72), note(72), FULL, 0.75, 0.6);
            triangle(b, i * 180, 90, note(48), note(48), 0.6, 0.6);
        }
        pulse(b, 540, 420, note(84), note(84), MID, 0.85, 1.2, 6, 0.006);
        pulse(b, 540, 420, note(79), note(79), THIN, 0.4, 1.2);
        triangle(b, 540, 420, note(60), note(60), 0.7, 1.2);
        noise(b, 540, 50, 1, 2, 0.45, 2);
        echo(b, 110, 0.3, 2);
        return finish(b, 0.6);
    }

    // 종소리: 얇은 펄스 + 한 옥타브 위 + 삼각파 바닥
    private static void bell(double[] b, int startMs, int ms, double freq) {
        pulse(b, startMs, ms, freq, freq, THIN, 0.8, 2.5);
        pulse(b, startMs, ms / 2, freq * 2, freq * 2, MID, 0.25, 3.5);
        triangle(b, startMs, ms, freq / 2, freq / 2, 0.6, 2.5);
    }

    // ===== 8비트 음원 =====

    private static double note(int midi) {
        return 440 * Math.pow(2, (midi - 69) / 12.0);
    }

    private static int len(int ms) {
        return (int) (RATE * ms / 1000);
    }

    private static double[] buffer(int ms) {
        return new double[len(ms)];
    }

    // 음량을 16단계로 끊는다. 옛날 게임기 음량 레지스터처럼 계단식이 된다
    private static double steps(double v) {
        return Math.round(Math.max(0, Math.min(1, v)) * 15) / 15.0;
    }

    // 짧게 올라갔다가 decay가 클수록 빨리 줄어드는 음량 곡선
    private static double envelope(int i, int n, double decay) {
        double attack = Math.min(1, i / (RATE * 0.003));
        double t = i / (double) n;
        double release = Math.min(1, (n - i) / (RATE * 0.006));
        return attack * Math.exp(-decay * t) * release;
    }

    private static void pulse(double[] b, int startMs, int ms, double from, double to,
                              double duty, double volume, double decay) {
        pulse(b, startMs, ms, from, to, duty, volume, decay, 0, 0);
    }

    // 펄스파. from에서 to로 음 높이를 미끄러뜨리고, vibratoHz를 주면 떨림을 넣는다
    private static void pulse(double[] b, int startMs, int ms, double from, double to,
                              double duty, double volume, double decay, double vibratoHz, double vibratoDepth) {
        int start = len(startMs), n = len(ms);
        double phase = 0;
        for (int i = 0; i < n && start + i < b.length; i++) {
            double t = i / (double) n;
            double freq = from * Math.pow(to / from, t);
            if (vibratoHz > 0 && i > RATE * 0.06) freq *= 1 + vibratoDepth * Math.sin(2 * Math.PI * vibratoHz * i / RATE);
            phase += freq / RATE;
            double wave = (phase % 1.0) < duty ? 1 : -1;
            b[start + i] += wave * steps(envelope(i, n, decay)) * volume * 0.5;
        }
    }

    // 삼각파: 게임기 베이스 채널처럼 계단 16칸으로 만든다
    private static void triangle(double[] b, int startMs, int ms, double from, double to, double volume, double decay) {
        int start = len(startMs), n = len(ms);
        double phase = 0;
        for (int i = 0; i < n && start + i < b.length; i++) {
            double t = i / (double) n;
            phase += from * Math.pow(to / from, t) / RATE;
            double p = phase % 1.0;
            double tri = p < 0.5 ? p * 4 - 1 : 3 - p * 4;
            tri = Math.round(tri * 7.5) / 7.5;
            b[start + i] += tri * steps(envelope(i, n, decay)) * volume * 0.6;
        }
    }

    // 잡음 채널: 정해진 간격마다 새 값을 뽑아 유지한다. 간격이 길수록 낮고 거친 소리
    private static void noise(double[] b, int startMs, int ms, double periodFrom, double periodTo,
                              double volume, double decay) {
        int start = len(startMs), n = len(ms);
        Random random = new Random(startMs * 31L + ms);
        double hold = 0;
        int counter = 0;
        for (int i = 0; i < n && start + i < b.length; i++) {
            double t = i / (double) n;
            int period = (int) Math.max(1, periodFrom + (periodTo - periodFrom) * t);
            if (counter-- <= 0) {
                hold = random.nextBoolean() ? 1 : -1;
                counter = period - 1;
            }
            b[start + i] += hold * steps(envelope(i, n, decay)) * volume * 0.45;
        }
    }

    // 메아리: 조금 늦게, 조금 작게 여러 번 겹친다
    private static void echo(double[] b, int delayMs, double gain, int repeats) {
        int d = len(delayMs);
        double[] src = b.clone();
        for (int r = 1; r <= repeats; r++) {
            double g = Math.pow(gain, r);
            for (int i = 0; i + d * r < b.length; i++) b[i + d * r] += src[i] * g;
        }
    }

    // 가장 큰 소리를 peak에 맞추고 16비트로 바꾼다
    private static byte[] finish(double[] s, double peak) {
        double max = 1e-9;
        for (double v : s) max = Math.max(max, Math.abs(v));
        double gain = peak / max;
        byte[] out = new byte[s.length * 2];
        for (int i = 0; i < s.length; i++) {
            int v = (int) (Math.max(-1, Math.min(1, s[i] * gain)) * 32767);
            out[i * 2] = (byte) v;
            out[i * 2 + 1] = (byte) (v >> 8);
        }
        return out;
    }
}

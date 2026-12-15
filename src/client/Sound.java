package client;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;

/**
 * 효과음. 소리 파일 없이 파형을 직접 계산해서 만든다 (16비트 모노 22050Hz).
 * 재생은 별도 스레드에서 해서 화면(EDT)이 멈추지 않게 한다.
 */
public final class Sound {
    private static final float RATE = 22050f;
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);
    private static final ExecutorService player = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "sound");
        t.setDaemon(true);
        return t;
    });

    // 미리 만들어 둔 소리
    private static final byte[] CORRECT = concat(tone(660, 70, 0.5), tone(990, 110, 0.5));
    private static final byte[] WRONG = buzz(150, 220);
    private static final byte[] TICK = tone(1800, 25, 0.35);
    private static final byte[] TICK_LAST = tone(2400, 35, 0.45);
    private static final byte[] BOOM = boom(800);
    private static final byte[] ITEM = sweep(500, 1600, 220);
    private static final byte[] MY_TURN = concat(tone(880, 60, 0.35), tone(1175, 80, 0.35));
    private static final byte[] CLICK = square(1400, 28, 0.22);                         // 8비트 딸깍
    private static final byte[] DENY = concat(square(220, 60, 0.2), square(180, 80, 0.2)); // 삑삑 (못 누름)
    private static final byte[] JOIN = concat(tone(988, 120, 0.4), tone(784, 220, 0.4));   // 띵동
    private static final byte[] LEAVE = concat(tone(523, 90, 0.35), tone(392, 160, 0.35));
    private static final byte[] NEW_ROOM = concat(tone(784, 70, 0.35), tone(988, 70, 0.35), tone(1319, 140, 0.35));
    private static final byte[] WIN = concat(tone(523, 110, 0.45), tone(659, 110, 0.45),
            tone(784, 110, 0.45), tone(1047, 260, 0.45));

    private static volatile boolean enabled = true;

    private Sound() {}

    public static void correct() { play(CORRECT); }
    public static void wrong() { play(WRONG); }
    public static void tick(boolean last) { play(last ? TICK_LAST : TICK); }
    public static void boom() { play(BOOM); }
    public static void item() { play(ITEM); }
    public static void myTurn() { play(MY_TURN); }
    public static void win() { play(WIN); }
    public static void join() { play(JOIN); }
    public static void click() { play(CLICK); }
    public static void deny() { play(DENY); }
    public static void leave() { play(LEAVE); }
    public static void newRoom() { play(NEW_ROOM); }

    public static boolean isEnabled() { return enabled; }
    public static void setEnabled(boolean on) { enabled = on; }

    private static void play(byte[] data) {
        if (!enabled) return;
        player.execute(() -> {
            try {
                Clip clip = AudioSystem.getClip();
                clip.open(FORMAT, data, 0, data.length);
                clip.addLineListener(e -> {
                    if (e.getType() == LineEvent.Type.STOP) clip.close();
                });
                clip.start();
            } catch (Exception e) {
                enabled = false; // 소리 장치가 없으면 조용히 끈다
            }
        });
    }

    // ===== 파형 만들기 =====

    // 사인파 한 음. 끝으로 갈수록 작아진다
    private static byte[] tone(double freq, int ms, double volume) {
        int n = (int) (RATE * ms / 1000);
        double[] s = new double[n];
        for (int i = 0; i < n; i++) {
            double env = Math.min(1, i / 60.0) * (1 - i / (double) n);
            s[i] = Math.sin(2 * Math.PI * freq * i / RATE) * env * volume;
        }
        return toBytes(s);
    }

    // 네모파 한 음: 옛날 게임기 같은 소리
    private static byte[] square(double freq, int ms, double volume) {
        int n = (int) (RATE * ms / 1000);
        double[] s = new double[n];
        for (int i = 0; i < n; i++) {
            double env = 1 - i / (double) n;
            s[i] = (Math.sin(2 * Math.PI * freq * i / RATE) >= 0 ? 1 : -1) * env * volume;
        }
        return toBytes(s);
    }

    // 낮고 거친 소리 (오답)
    private static byte[] buzz(double freq, int ms) {
        int n = (int) (RATE * ms / 1000);
        double[] s = new double[n];
        for (int i = 0; i < n; i++) {
            double env = Math.min(1, i / 80.0) * (1 - i / (double) n);
            double square = Math.sin(2 * Math.PI * freq * i / RATE) > 0 ? 1 : -1;
            s[i] = square * env * 0.25;
        }
        return toBytes(s);
    }

    // 높이가 올라가는 소리 (아이템)
    private static byte[] sweep(double from, double to, int ms) {
        int n = (int) (RATE * ms / 1000);
        double[] s = new double[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            phase += 2 * Math.PI * (from + (to - from) * t) / RATE;
            s[i] = Math.sin(phase) * (1 - t) * 0.4;
        }
        return toBytes(s);
    }

    // 폭발: 잡음을 부드럽게 만든 것 + 낮게 떨어지는 음
    private static byte[] boom(int ms) {
        int n = (int) (RATE * ms / 1000);
        double[] s = new double[n];
        Random random = new Random(7);
        double smooth = 0, phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            double env = Math.exp(-4.5 * t);
            smooth += (random.nextDouble() * 2 - 1 - smooth) * 0.12; // 고음을 깎은 잡음
            phase += 2 * Math.PI * (90 - 50 * t) / RATE;
            s[i] = (smooth * 2.2 + Math.sin(phase) * 0.6) * env * 0.7;
        }
        return toBytes(s);
    }

    private static byte[] toBytes(double[] samples) {
        byte[] out = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            int v = (int) (Math.max(-1, Math.min(1, samples[i])) * 32767);
            out[i * 2] = (byte) v;
            out[i * 2 + 1] = (byte) (v >> 8);
        }
        return out;
    }

    private static byte[] concat(byte[]... parts) {
        int len = 0;
        for (byte[] p : parts) len += p.length;
        byte[] out = new byte[len];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }
}

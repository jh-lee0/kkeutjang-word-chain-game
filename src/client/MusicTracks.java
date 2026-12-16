package client;

import java.util.Random;

/**
 * 배경음 두 곡을 코드로 만든다. 음악 파일 없이, 악보(코드 진행, 베이스, 반주, 멜로디)를 소리 파형으로 바꾼다.
 *   메뉴 곡: 로그인 ~ 메인 ~ 로비 ~ 방 대기실에서 이어서 나온다 (밝고 통통 튀는 느낌)
 *   게임 곡: 게임이 진행되는 동안 나온다 (같은 밝기에 더 빠르게 몰아치는 느낌)
 *
 * 악보 적는 법: 한 마디를 8칸(8분음표)으로 나누고 칸마다 한 글자를 쓴다.
 *   "-" 앞 음을 늘인다, "." 쉰다, "C" 그 마디 화음을 한꺼번에, 숫자 1 3 5 8 은 그 마디 화음의 몇 번째 음인지,
 *   E5, F#5 같은 음 이름은 멜로디. 북은 k(큰북) s(작은북) h(하이햇).
 * 만든 곡은 한 번만 계산해 두고 다시 쓴다.
 */
public final class MusicTracks {
    private static final int RATE = 22050;   // Music의 AudioFormat과 같은 값
    private static byte[] menu;
    private static byte[] game;

    private MusicTracks() {}

    public static synchronized byte[] menu() {
        if (menu == null) menu = render(menuSong());
        return menu;
    }

    public static synchronized byte[] game() {
        if (game == null) game = render(gameSong());
        return game;
    }

    // ===== 곡 =====

    /** 한 곡의 악보와 악기 설정 */
    private static class Song {
        double stepSec;                      // 한 칸(8분음표) 길이
        String[] chords;                     // 마디마다 화음
        String bass, comp, arp, drums;       // 매 마디 되풀이하는 패턴 (없으면 null)
        String[] melody;                     // 마디마다 멜로디
        String compInst = "ep", arpInst = "marimba", melInst = "bell";
        double bassVol = 0.6, compVol = 0.14, arpVol = 0.14, drumVol = 0.3, melVol = 0.42;
        double cutoff = 3000;                // 이보다 높은 소리는 깎는다 (네모파의 따가운 고음을 부드럽게)
        double echo = 0.25;                  // 메아리 크기
    }

    private static double step(int bpm) {
        return 60.0 / bpm / 2;
    }

    // 메뉴 곡: C장조 120 BPM, 벨 소리 멜로디와 통통 튀는 베이스
    private static Song menuSong() {
        Song s = new Song();
        s.stepSec = step(120);
        s.cutoff = 3200;
        s.chords = new String[]{"C", "Am", "F", "G", "C", "Am", "F", "G"};
        s.bass = "1 . 8 . 5 . 8 .";
        s.comp = ". C . C . C . C";
        s.drums = "k h s h k h s h";
        s.melInst = "bell";
        s.melody = new String[]{
                "E5 G5 . C6 - B5 . G5", "A5 - - - E5 - - -", "F5 A5 . C6 - A5 . F5", "G5 - - - D5 - . .",
                "E5 G5 . C6 - E6 . C6", "D6 - C6 - A5 - - -", "F5 A5 . C6 - D6 . C6", "B5 - - - G5 - . ."};
        return s;
    }

    // 게임 곡: B단조 152 BPM, 8분음표로 달리는 베이스와 마림바, 플루트 멜로디
    private static Song gameSong() {
        Song s = new Song();
        s.stepSec = step(152);
        s.chords = new String[]{"Bm", "G", "D", "A", "Bm", "G", "A", "A"};
        s.bass = "1 1 1 1 1 1 1 1";
        s.bassVol = 0.4;
        s.arp = "1 5 8 5 1 5 8 5";
        s.drums = "k h s h k h s h";
        s.melInst = "flute";
        s.melody = new String[]{
                "F#5 - - - B5 - - -", "B5 - A5 - G5 - D5 -", "F#5 - - - A5 - D6 -", "C#6 - - - A5 - - -",
                "F#6 - - - D6 - B5 -", "D6 - B5 - G5 - B5 -", "C#6 - - - E6 - - -", "A5 - B5 - C#6 - E6 -"};
        return s;
    }

    // ===== 악보 → 소리 =====

    private static double[] buf;                       // 계산 중인 소리 (-1 ~ 1 근처의 실수)
    private static final Random noise = new Random(7); // 북 소리용 잡음 (항상 같은 소리가 나게 씨앗 고정)

    private static byte[] render(Song g) {
        int bars = g.chords.length;
        int loopLen = (int) (bars * 8 * g.stepSec * RATE);
        buf = new double[loopLen + RATE];               // 끝 음의 여운이 넘칠 자리 1초를 더 둔다

        for (int b = 0; b < bars; b++) {
            int[] chord = chord(g.chords[b]);
            pattern(g, g.bass, b, chord, "bass", 2, g.bassVol);
            pattern(g, g.comp, b, chord, g.compInst, 4, g.compVol);
            pattern(g, g.arp, b, chord, g.arpInst, 4, g.arpVol);
            if (g.drums != null) {
                String[] d = tokens(g.drums);
                for (int i = 0; i < d.length; i++) drum(time(g, b, i), d[i].charAt(0), g.drumVol);
            }
            String[] m = tokens(g.melody[b]);
            for (int i = 0; i < m.length; i++) {
                if (m[i].equals(".") || m[i].equals("-")) continue;
                note(time(g, b, i), holdLength(m, i) * g.stepSec * 0.95, midi(m[i]), g.melInst, g.melVol);
            }
        }

        // 메아리: 한 칸 반 늦게 작게 한 번 더
        int delay = (int) (g.stepSec * 1.5 * RATE);
        double[] dry = buf.clone();
        for (int i = delay; i < buf.length; i++) buf[i] += dry[i - delay] * g.echo;

        // 반복 재생할 때 이음새가 끊기지 않게, 끝을 넘친 여운을 곡 앞부분에 겹친다
        double[] loop = new double[loopLen];
        for (int i = 0; i < buf.length; i++) loop[i % loopLen] += buf[i];

        // 높은 소리 깎기 (2단 저역 통과 필터).
        // 한 바퀴를 먼저 돌려 필터를 곡 끝 상태로 맞춘 뒤 두 번째 바퀴 결과를 쓴다. 그래야 곡 끝과 처음이 매끄럽게 이어진다
        double a = 1 - Math.exp(-2 * Math.PI * g.cutoff / RATE), y1 = 0, y2 = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < loopLen; i++) {
                y1 += a * (loop[i] - y1);
                y2 += a * (y1 - y2);
                if (pass == 1) loop[i] = y2;
            }
        }

        // 가장 큰 소리에 맞춰 16비트 소리 데이터로 바꾼다 (효과음보다 작게 0.4배)
        double peak = 1e-9;
        for (double v : loop) peak = Math.max(peak, Math.abs(v));
        byte[] out = new byte[loopLen * 2];
        for (int i = 0; i < loopLen; i++) {
            int v = (int) (loop[i] / peak * 0.4 * 32767);
            out[2 * i] = (byte) v;            // 리틀 엔디언: 낮은 바이트 먼저
            out[2 * i + 1] = (byte) (v >> 8);
        }
        buf = null;
        return out;
    }

    // 한 마디 패턴을 그 마디 화음으로 연주한다
    private static void pattern(Song g, String pat, int bar, int[] chord, String inst, int octave, double vol) {
        if (pat == null) return;
        String[] t = tokens(pat);
        for (int i = 0; i < t.length; i++) {
            if (t[i].equals(".") || t[i].equals("-")) continue;
            double start = time(g, bar, i), dur = holdLength(t, i) * g.stepSec * 0.92;
            if (t[i].equals("C")) {
                for (int n : chord) note(start, dur, 12 * (octave + 1) + n + (n < 5 ? 12 : 0), inst, vol / Math.sqrt(chord.length));
            } else {
                note(start, dur, degree(chord, t[i], octave), inst, vol);
            }
        }
    }

    // i번째 칸부터 "-"가 이어지는 만큼이 음 길이(칸 수)
    private static int holdLength(String[] t, int i) {
        int len = 1;
        while (i + len < t.length && t[i + len].equals("-")) len++;
        return len;
    }

    private static double time(Song g, int bar, int step) {
        return (bar * 8 + step) * g.stepSec;
    }

    private static String[] tokens(String s) {
        return s.trim().split("\\s+");
    }

    // "Am" → 화음을 이루는 음들 (C=0 기준 반음 수). 장3화음, m(단3화음)만 쓴다
    private static int[] chord(String name) {
        int root = "C D EF G A B".indexOf(name.charAt(0));
        int i = 1;
        if (i < name.length() && name.charAt(i) == '#') { root++; i++; }
        boolean minor = name.substring(i).equals("m");
        return new int[]{root, root + (minor ? 3 : 4), root + 7};
    }

    // 패턴의 숫자(1, 3, 5, 8)를 실제 음 번호로
    private static int degree(int[] chord, String tok, int octave) {
        int v = switch (tok) {
            case "3" -> chord[1];
            case "5" -> chord[2];
            case "8" -> chord[0] + 12;
            default -> chord[0];
        };
        return 12 * (octave + 1) + v;
    }

    // "F#5" → 음 번호 (가운데 도 C4 = 60)
    private static int midi(String name) {
        int s = "C D EF G A B".indexOf(name.charAt(0));
        int i = 1;
        if (name.charAt(1) == '#') { s++; i = 2; }
        return 12 * (Integer.parseInt(name.substring(i)) + 1) + s;
    }

    // ===== 악기 =====

    // 음 하나를 buf에 더한다. 파형(악기 소리) x 음량 변화(엔벨로프)
    private static void note(double startSec, double dur, int midi, String inst, double vol) {
        double freq = 440 * Math.pow(2, (midi - 69) / 12.0);
        int s0 = (int) (startSec * RATE), n = (int) ((dur + release(inst)) * RATE);
        double phase = 0;
        for (int i = 0; i < n && s0 + i < buf.length; i++) {
            double t = i / (double) RATE;
            double env = envelope(inst, t, dur);
            if (env <= 0) continue;
            double f = freq;
            if (inst.equals("flute") && t > 0.18) f *= 1 + 0.006 * Math.sin(2 * Math.PI * 5.2 * t); // 길게 끌면 살짝 떨림
            phase += f / RATE;
            double p = phase % 1;
            double tri = p < 0.5 ? 4 * p - 1 : 3 - 4 * p;   // 삼각파
            tri = Math.round(tri * 7.5) / 7.5;              // 16단계로 끊어 옛날 게임기 소리처럼
            double x = switch (inst) {
                case "bell" -> tri * 0.8 + 0.25 * Math.sin(4 * Math.PI * phase) * Math.exp(-6 * t);
                case "ep" -> tri * 0.7 + 0.3 * (p < 0.125 ? 1 : -1);
                case "marimba" -> Math.sin(2 * Math.PI * phase) + 0.3 * Math.sin(8 * Math.PI * phase) * Math.exp(-20 * t);
                default -> tri; // bass, flute
            };
            buf[s0 + i] += x * steps16(env) * vol;
        }
    }

    // 음을 뗀 뒤 소리가 사라지는 시간
    private static double release(String inst) {
        return switch (inst) {
            case "bell", "ep" -> 0.4;
            case "marimba" -> 0.1;
            default -> 0.06;
        };
    }

    // 시간에 따른 음량: 시작(어택) → 악기별로 줄어듦 → 뗀 뒤 사라짐
    private static double envelope(String inst, double t, double dur) {
        double attack = Math.min(1, t / (inst.equals("flute") ? 0.02 : 0.004));
        double body = switch (inst) {
            case "bell" -> Math.exp(-2.5 * t);
            case "ep" -> Math.exp(-2.2 * t);
            case "marimba" -> Math.exp(-9 * t);
            case "bass" -> 0.9 - 0.3 * Math.min(1, t / 0.4);
            default -> 0.85 - 0.25 * Math.min(1, t / 0.5);
        };
        double rel = t <= dur ? 1 : Math.max(0, 1 - (t - dur) / release(inst));
        return attack * body * rel;
    }

    // 북 소리. 큰북은 음이 빠르게 내려가는 삼각파, 작은북과 하이햇은 잡음
    private static void drum(double startSec, char kind, double vol) {
        int s0 = (int) (startSec * RATE);
        switch (kind) {
            case 'k' -> {
                double phase = 0;
                for (int i = 0; i < RATE * 0.14 && s0 + i < buf.length; i++) {
                    double t = i / (double) RATE;
                    phase += (150 * Math.exp(-t * 25) + 45) / RATE;
                    double p = phase % 1;
                    double tri = p < 0.5 ? 4 * p - 1 : 3 - 4 * p;
                    buf[s0 + i] += tri * steps16(Math.exp(-t * 18)) * vol * 1.2;
                }
            }
            case 's' -> noiseHit(s0, 0.12, 2, 25, vol * 0.5);
            case 'h' -> noiseHit(s0, 0.03, 1, 90, vol * 0.25);
            default -> { }
        }
    }

    // period 칸마다 +1/-1을 무작위로 바꾸는 잡음. period가 클수록 낮고 두꺼운 소리
    private static void noiseHit(int s0, double dur, int period, double decay, double vol) {
        double hold = 0;
        for (int i = 0; i < RATE * dur && s0 + i < buf.length; i++) {
            if (i % period == 0) hold = noise.nextBoolean() ? 1 : -1;
            buf[s0 + i] += hold * steps16(Math.exp(-i / (double) RATE * decay)) * vol;
        }
    }

    // 음량을 16단계로 끊는다 (옛날 게임기 느낌)
    private static double steps16(double v) {
        return Math.round(v * 15) / 15.0;
    }
}

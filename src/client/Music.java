package client;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

// 배경음 (한 곡을 계속 반복, 켜짐 여부와 크기는 설정 파일에 저장)
public final class Music {
    private static final AudioFormat FORMAT = new AudioFormat(22050f, 16, 1, true, false);

    private static boolean enabled = Settings.getBoolean(Settings.BGM_ON, true);
    private static int volume = Settings.getInt(Settings.BGM_VOLUME, 50);
    private static byte[] track;   // 지금 틀어야 하는 곡 (꺼져 있어도 기억했다가 켜면 이어서 틂)
    private static Clip clip;

    private Music() {}

    // 곡 바꾸기 (같은 곡이면 끊지 않고 그대로, null이면 멈춤)
    public static synchronized void play(byte[] newTrack) {
        if (newTrack == track) return;
        track = newTrack;
        restart();
    }

    public static synchronized boolean isEnabled() { return enabled; }

    public static synchronized void setEnabled(boolean on) {
        enabled = on;
        Settings.set(Settings.BGM_ON, on);
        restart();
    }

    public static synchronized int getVolume() { return volume; }

    public static synchronized void setVolume(int percent) {
        volume = Math.max(0, Math.min(100, percent));
        Settings.set(Settings.BGM_VOLUME, volume);
        if (clip != null) Sound.applyVolume(clip, volume);
    }

    private static void restart() {
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
        if (!enabled || track == null) return;
        try {
            clip = AudioSystem.getClip();
            clip.open(FORMAT, track, 0, track.length);
            Sound.applyVolume(clip, volume);
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        } catch (Exception e) {
            clip = null; // 소리 장치가 없으면 배경음 없이 진행
        }
    }
}

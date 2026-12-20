package client;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

// 사용자 설정 (효과음, 배경음, 캐릭터)을 파일에 저장해서 다시 켜도 유지
public final class Settings {
    private static final File FILE = new File(System.getProperty("user.home"), "kkeutjang-settings.properties");
    private static final Properties props = load();

    public static final String SFX_ON = "sfxOn";
    public static final String SFX_VOLUME = "sfxVolume";   // 0 ~ 100
    public static final String BGM_ON = "bgmOn";
    public static final String BGM_VOLUME = "bgmVolume";   // 0 ~ 100
    public static final String CHARACTER = "character";    // 고른 캐릭터 번호 (0 ~ 3)

    private Settings() {}

    private static Properties load() {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(FILE)) {
            p.load(in);
        } catch (IOException e) {
            // 처음 실행이라 파일이 없으면 기본값 사용
        }
        return p;
    }

    public static synchronized boolean getBoolean(String key, boolean def) {
        return Boolean.parseBoolean(props.getProperty(key, String.valueOf(def)));
    }

    public static synchronized int getInt(String key, int def) {
        try {
            return Integer.parseInt(props.getProperty(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static synchronized void set(String key, Object value) {
        props.setProperty(key, String.valueOf(value));
        try (OutputStream out = new FileOutputStream(FILE)) {
            props.store(out, "kkeutjang settings");
        } catch (IOException e) {
            System.out.println("설정 저장 실패: " + e.getMessage());
        }
    }
}

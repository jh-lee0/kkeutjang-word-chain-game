package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Window;
import java.util.function.Consumer;

import javax.swing.JPanel;
import javax.swing.JSlider;

/**
 * 설정 창. 효과음과 배경음을 각각 켜고 끄고, 크기를 조절한다. 바꾸면 바로 저장된다.
 */
public class SettingsDialog extends PixelDialog {

    public SettingsDialog(Window owner) {
        super(owner, "설정", Theme.INFO, 440, 360);

        JPanel rows = new JPanel(new GridLayout(4, 1, 0, 6));
        rows.setOpaque(false);

        rows.add(Theme.label("효과음", Theme.BODY_BOLD, Theme.TEXT));
        rows.add(soundRow(Sound.isEnabled(), Sound.getVolume(), Sound::setEnabled, volume -> {
            Sound.setVolume(volume);
            Sound.correct(); // 바꾼 크기를 바로 들어 볼 수 있게
        }));
        rows.add(Theme.label("배경음", Theme.BODY_BOLD, Theme.TEXT));
        rows.add(soundRow(Music.isEnabled(), Music.getVolume(), Music::setEnabled, Music::setVolume));
        body.add(rows, BorderLayout.NORTH);
    }

    // [켬/끔] 버튼 + 크기 막대 한 줄
    private static JPanel soundRow(boolean on, int volume, Consumer<Boolean> onToggle, Consumer<Integer> onVolume) {
        Theme.RoundButton toggle = Theme.button("", Theme.SUCCESS);
        toggle.setPreferredSize(new Dimension(80, 36));
        showToggle(toggle, on);
        JSlider slider = Theme.slider(volume);
        slider.setEnabled(on);

        toggle.addActionListener(e -> {
            boolean next = !toggle.getText().equals("켬");
            showToggle(toggle, next);
            slider.setEnabled(next);
            onToggle.accept(next);
        });
        // 끌어서 놓았을 때 한 번만 적용한다 (끄는 동안 계속 저장하지 않게)
        slider.addChangeListener(e -> {
            if (!slider.getValueIsAdjusting()) onVolume.accept(slider.getValue());
        });

        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        row.add(toggle, BorderLayout.WEST);
        row.add(slider, BorderLayout.CENTER);
        return row;
    }

    private static void showToggle(Theme.RoundButton toggle, boolean on) {
        toggle.setText(on ? "켬" : "끔");
        toggle.setColor(on ? Theme.SUCCESS : Theme.DISABLED_BUTTON);
    }
}

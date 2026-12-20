package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Window;

import javax.swing.JPanel;

// 캐릭터 선택 창
public class CharacterDialog extends PixelDialog {
    private final Theme.RoundButton[] buttons = new Theme.RoundButton[Protocol.CHARACTER_COUNT];
    private int selected;

    private CharacterDialog(Window owner, int current) {
        super(owner, "캐릭터", Theme.ACCENT, 440, 420);
        selected = current;

        JPanel grid = new JPanel(new GridLayout(2, 2, 12, 12));
        grid.setOpaque(false);
        for (int i = 0; i < buttons.length; i++) {
            int index = i;
            Theme.RoundButton b = Theme.button("", Theme.SURFACE_LIGHT);
            b.setIcon(Images.icon("char" + i + "_idle", 4));
            b.setPreferredSize(new Dimension(0, 130));
            b.addActionListener(e -> select(index));
            buttons[i] = b;
            grid.add(b);
        }
        body.add(Theme.label("게임판에서 쓸 캐릭터를 고르세요", Theme.BODY_BOLD, Theme.TEXT_MUTED), BorderLayout.NORTH);
        body.add(grid, BorderLayout.CENTER);
        select(current);
    }

    // 고른 캐릭터에만 테두리 표시
    private void select(int index) {
        selected = index;
        for (int i = 0; i < buttons.length; i++) {
            buttons[i].setColor(i == index ? Theme.SEAT_COLORS[i] : Theme.SURFACE_LIGHT);
            buttons[i].setOutline(i == index ? Theme.ACCENT : null);
        }
    }

    // 창을 띄우고 고른 캐릭터 번호를 돌려줌
    public static int choose(Window owner, int current) {
        CharacterDialog d = new CharacterDialog(owner, current);
        d.setVisible(true); // 창이 닫힐 때까지 여기서 기다림
        return d.selected;
    }

    // 저장된 캐릭터 번호 (범위 밖이면 0번)
    public static int saved() {
        int n = Settings.getInt(Settings.CHARACTER, 0);
        return n >= 0 && n < Protocol.CHARACTER_COUNT ? n : 0;
    }
}

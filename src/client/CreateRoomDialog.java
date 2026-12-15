package client;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * 방 만들기 옵션 창. 확인을 누르면 isConfirmed()가 true가 되고, 입력값을 getter로 꺼낸다.
 */
public class CreateRoomDialog extends JDialog {
    // 난이도 이름과 제한시간(초)
    private static final String[] DIFFICULTY_NAMES = {"쉬움 (15초)", "보통 (10초)", "어려움 (5초)"};
    private static final int[] DIFFICULTY_SECONDS = {15, 10, 5};

    private final JTextField txtTitle = Theme.textField();
    private final JComboBox<String> cbDifficulty = Theme.comboBox(DIFFICULTY_NAMES);
    private final JComboBox<Integer> cbHp = Theme.comboBox(new Integer[]{3, 4, 5});
    private final JComboBox<Integer> cbMaxPlayers = Theme.comboBox(new Integer[]{2, 3, 4});
    private boolean confirmed = false;

    public CreateRoomDialog(JFrame owner, String username) {
        super(owner, "방 만들기", true); // true: 이 창을 닫을 때까지 뒤 화면을 막는 모달 창
        setSize(360, 470);
        setLocationRelativeTo(owner);
        setResizable(false);

        JPanel root = new Theme.BackgroundPanel(new BorderLayout(0, 16));
        root.setBorder(BorderFactory.createEmptyBorder(18, 24, 20, 24));
        setContentPane(root);

        txtTitle.setText(username + "님의 방");
        cbMaxPlayers.setSelectedItem(4);

        root.add(Theme.label("새 방 만들기", Theme.TITLE, Theme.PRIMARY), BorderLayout.NORTH);

        JPanel form = Theme.card();
        form.setLayout(new GridLayout(8, 1, 0, 4));
        form.setBorder(BorderFactory.createEmptyBorder(12, 16, 14, 16));
        form.add(Theme.label("방 제목", Theme.BODY_BOLD, Theme.TEXT));
        form.add(txtTitle);
        form.add(Theme.label("난이도 (턴 제한시간)", Theme.BODY_BOLD, Theme.TEXT));
        form.add(cbDifficulty);
        form.add(Theme.label("시작 체력", Theme.BODY_BOLD, Theme.TEXT));
        form.add(cbHp);
        form.add(Theme.label("최대 인원", Theme.BODY_BOLD, Theme.TEXT));
        form.add(cbMaxPlayers);
        root.add(form, BorderLayout.CENTER);

        JButton btnOk = Theme.button("만들기", Theme.PRIMARY);
        JButton btnCancel = Theme.button("취소", Theme.SURFACE_LIGHT);
        btnOk.setPreferredSize(new java.awt.Dimension(96, 40));
        btnCancel.setPreferredSize(new java.awt.Dimension(96, 40));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(btnCancel);
        buttons.add(btnOk);
        root.add(buttons, BorderLayout.SOUTH);

        btnOk.addActionListener(e -> {
            confirmed = true;
            dispose();
        });
        btnCancel.addActionListener(e -> dispose());
        txtTitle.addActionListener(e -> btnOk.doClick());
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    // 서버 메시지 구분자(| , ;)는 제목에 쓸 수 없으므로 지운다
    public String getRoomTitle() {
        return txtTitle.getText().replaceAll("[|,;]", "").trim();
    }

    public int getTimeLimit() {
        return DIFFICULTY_SECONDS[cbDifficulty.getSelectedIndex()];
    }

    public int getStartHp() {
        return (Integer) cbHp.getSelectedItem();
    }

    public int getMaxPlayers() {
        return (Integer) cbMaxPlayers.getSelectedItem();
    }

    // 방 목록에서 제한시간을 난이도 이름으로 바꿔 보여 줄 때 쓴다
    public static String difficultyName(int seconds) {
        for (int i = 0; i < DIFFICULTY_SECONDS.length; i++) {
            if (DIFFICULTY_SECONDS[i] == seconds) return DIFFICULTY_NAMES[i];
        }
        return seconds + "초";
    }
}

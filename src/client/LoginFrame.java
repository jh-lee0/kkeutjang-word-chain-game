package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.IOException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * 첫 화면. 닉네임과 서버 주소를 입력받아 접속하고, 서버가 닉네임을 받아 주면(WELCOME) 메인 화면으로 넘어간다.
 * 이미 접속 중인 닉네임이면 서버가 거절(JOIN_FAIL)하므로 이 화면에 남아 다른 닉네임을 넣게 한다.
 */
public class LoginFrame extends JFrame implements ServerConnection.MessageListener {
    private final JTextField txtUserName = Theme.textField();
    private final JTextField txtIpAddress = Theme.textField();
    private final JTextField txtPortNumber = Theme.textField();
    private final JButton btnConnect = Theme.button("접속하기", Theme.PRIMARY);
    private ServerConnection connection; // 서버의 답을 기다리는 연결 (답이 오기 전에는 화면을 넘기지 않는다)

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }

    public LoginFrame() {
        setTitle("끝장 - 접속");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(420, 640);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel root = new Theme.BackgroundPanel(new BorderLayout(0, 16), true);
        root.setBorder(BorderFactory.createEmptyBorder(18, 40, 28, 40));
        setContentPane(root);

        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildForm(), BorderLayout.CENTER);

        btnConnect.setFont(Theme.HEADING);
        btnConnect.setPreferredSize(new Dimension(0, 48));
        root.add(btnConnect, BorderLayout.SOUTH);

        btnConnect.addActionListener(e -> connect());
        Music.play(MusicTracks.menu()); // 메뉴 곡은 로그인 창부터 방 대기실까지 이어서 나온다
        Thread preload = new Thread(MusicTracks::game); // 게임 곡은 미리 만들어 두어 게임 시작 때 멈칫하지 않게
        preload.setDaemon(true);
        preload.start();
        txtUserName.addActionListener(e -> btnConnect.doClick()); // Enter도 버튼을 누른 것처럼 (눌림 모양 + 소리)
    }

    // 폭탄 그림 + 게임 이름
    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);

        JPanel logoRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        logoRow.setOpaque(false);
        logoRow.add(new BombLogo(150));
        header.add(logoRow, BorderLayout.NORTH);

        JLabel title = Theme.label("끝장", Theme.LOGO, Theme.PRIMARY);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel subtitle = Theme.label("폭탄 돌리기 끝말잇기 (2~4인)", Theme.BODY_BOLD, Theme.ACCENT);
        subtitle.setHorizontalAlignment(SwingConstants.CENTER);
        JPanel texts = new JPanel(new BorderLayout(0, 2));
        texts.setOpaque(false);
        texts.add(title, BorderLayout.CENTER);
        texts.add(subtitle, BorderLayout.SOUTH);
        header.add(texts, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildForm() {
        txtIpAddress.setText("127.0.0.1");
        txtPortNumber.setText(String.valueOf(Protocol.PORT));

        JPanel card = Theme.card();
        card.setLayout(new GridLayout(6, 1, 0, 4));
        card.setBorder(BorderFactory.createEmptyBorder(14, 18, 16, 18));
        card.add(Theme.label("닉네임", Theme.BODY_BOLD, Theme.TEXT));
        card.add(txtUserName);
        card.add(Theme.label("서버 IP", Theme.BODY_BOLD, Theme.TEXT_MUTED));
        card.add(txtIpAddress);
        card.add(Theme.label("포트", Theme.BODY_BOLD, Theme.TEXT_MUTED));
        card.add(txtPortNumber);
        return card;
    }

    private void connect() {
        String username = txtUserName.getText().trim();
        if (username.isEmpty()) {
            Theme.message(this, "알림", "닉네임을 입력하세요.", false);
            return;
        }

        int port;
        try {
            port = Integer.parseInt(txtPortNumber.getText().trim());
        } catch (NumberFormatException e) {
            Theme.message(this, "알림", "포트 번호가 올바르지 않습니다.", false);
            return;
        }

        try {
            connection = new ServerConnection(txtIpAddress.getText().trim(), port);
            connection.setListener(this);   // 수신 시작 전에 메시지를 받을 화면을 먼저 정한다
            connection.start(username, CharacterDialog.saved());
            btnConnect.setEnabled(false);   // 서버의 답을 기다리는 동안 두 번 접속하지 않게
        } catch (IOException e) {
            Theme.message(this, "접속 실패", "서버에 접속할 수 없습니다.\n" + e.getMessage(), true);
        }
    }

    @Override
    public void onMessage(String cmd, String body) {
        switch (cmd) {
            case Protocol.WELCOME -> {
                MainFrame main = new MainFrame(connection, body); // body: 서버가 확정한 닉네임
                connection.setListener(main);
                Theme.placeLike(main, this);
                main.setVisible(true);
                Sound.login();
                dispose();
            }
            case Protocol.JOIN_FAIL -> {
                connection.close();
                connection = null;
                btnConnect.setEnabled(true);
                Theme.message(this, "접속 실패", body, true);
                txtUserName.requestFocus();
                txtUserName.selectAll();
            }
            default -> { }
        }
    }

    @Override
    public void onDisconnected() {
        connection = null;
        btnConnect.setEnabled(true);
        Theme.message(this, "접속 실패", "서버와 연결이 끊어졌습니다.", true);
    }
}

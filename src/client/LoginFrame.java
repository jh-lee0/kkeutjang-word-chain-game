package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionListener;
import java.io.IOException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * 첫 화면. 닉네임과 서버 주소를 입력받아 접속하고 로비로 넘어간다.
 */
public class LoginFrame extends JFrame {
    private final JTextField txtUserName = Theme.textField();
    private final JTextField txtIpAddress = Theme.textField();
    private final JTextField txtPortNumber = Theme.textField();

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

        JButton btnConnect = Theme.button("접속하기", Theme.PRIMARY);
        btnConnect.setFont(Theme.HEADING);
        btnConnect.setPreferredSize(new Dimension(0, 48));
        root.add(btnConnect, BorderLayout.SOUTH);

        ActionListener connect = e -> connect();
        btnConnect.addActionListener(connect);
        txtUserName.addActionListener(connect);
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
            JOptionPane.showMessageDialog(this, "닉네임을 입력하세요.");
            return;
        }

        int port;
        try {
            port = Integer.parseInt(txtPortNumber.getText().trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "포트 번호가 올바르지 않습니다.");
            return;
        }

        try {
            ServerConnection connection = new ServerConnection(txtIpAddress.getText().trim(), port);
            LobbyFrame lobby = new LobbyFrame(connection);
            connection.setListener(lobby);   // 수신 시작 전에 메시지를 받을 화면을 먼저 정한다
            connection.start(username);
            lobby.setVisible(true);
            dispose();
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "서버에 접속할 수 없습니다.\n" + e.getMessage(),
                    "접속 실패", JOptionPane.ERROR_MESSAGE);
        }
    }
}

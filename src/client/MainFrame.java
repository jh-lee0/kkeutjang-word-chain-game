package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * 메인 화면. 로그인하면 처음 나오는 화면으로, 게임 시작(로비), 캐릭터, 랭킹, 게임 방법, 설정, 종료 메뉴가 있다.
 * 로비에서 [메인으로]를 누르면 다시 이 화면으로 돌아온다.
 */
public class MainFrame extends JFrame implements ServerConnection.MessageListener {
    private final ServerConnection connection;
    private final JLabel lblWelcome = Theme.label("", Theme.BODY_BOLD, Theme.ACCENT);
    private final String username;
    private LobbyFrame lobby;              // 처음 [게임 시작]을 누를 때 만든다
    private RankingDialog rankingDialog;   // 랭킹 창이 열려 있는 동안 서버 응답을 넘겨준다

    public MainFrame(ServerConnection connection, String username) {
        this.connection = connection;
        this.username = username;

        setTitle("끝장 (" + username + ")");
        setSize(440, 760);
        setLocationRelativeTo(null);
        setResizable(false);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exitApp();
            }
        });

        JPanel root = new Theme.BackgroundPanel(new BorderLayout(0, 18), true);
        root.setBorder(BorderFactory.createEmptyBorder(18, 50, 24, 50));
        setContentPane(root);

        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildMenu(), BorderLayout.CENTER);
        lblWelcome.setText(username + "님, 환영합니다");
        lblWelcome.setHorizontalAlignment(SwingConstants.CENTER);
        lblWelcome.setHorizontalTextPosition(SwingConstants.RIGHT);
        lblWelcome.setIconTextGap(10);
        showCharacter();
        root.add(lblWelcome, BorderLayout.SOUTH);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 2));
        header.setOpaque(false);
        JPanel logoRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        logoRow.setOpaque(false);
        logoRow.add(new BombLogo(120));
        header.add(logoRow, BorderLayout.NORTH);

        JLabel title = Theme.label("끝장", Theme.LOGO, Theme.PRIMARY);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        header.add(title, BorderLayout.CENTER);
        JLabel subtitle = Theme.label("폭탄 돌리기 끝말잇기", Theme.BODY_BOLD, Theme.ACCENT);
        subtitle.setHorizontalAlignment(SwingConstants.CENTER);
        header.add(subtitle, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildMenu() {
        JPanel menu = new JPanel(new GridLayout(6, 1, 0, 12));
        menu.setOpaque(false);
        menu.add(menuButton("게임 시작", Theme.PRIMARY, this::openLobby));
        menu.add(menuButton("캐릭터", Theme.NEUTRAL, this::openCharacter));
        menu.add(menuButton("랭킹", Theme.NEUTRAL, this::openRanking));
        menu.add(menuButton("게임 방법", Theme.NEUTRAL, () -> new HelpDialog(this).setVisible(true)));
        menu.add(menuButton("설정", Theme.NEUTRAL, () -> new SettingsDialog(this).setVisible(true)));
        menu.add(menuButton("종료", Theme.DANGER, this::exitApp));
        return menu;
    }

    private static Theme.RoundButton menuButton(String text, Color color, Runnable action) {
        Theme.RoundButton b = Theme.button(text, color);
        b.setFont(Theme.HEADING.deriveFont(18f));
        b.setPreferredSize(new Dimension(0, 52));
        b.addActionListener(e -> action.run());
        return b;
    }

    // 로비로 이동. 로비가 서버 메시지를 받도록 바꾸고 이 창은 숨긴다
    private void openLobby() {
        if (lobby == null) lobby = new LobbyFrame(connection, this, username);
        connection.setListener(lobby);
        lobby.enter();
        setVisible(false);
    }

    // 로비에서 [메인으로]를 눌렀을 때
    public void returnToMain() {
        connection.setListener(this);
        setVisible(true);
    }

    // 캐릭터를 고르면 저장하고 서버에 알린다 (다음 접속 때도 같은 캐릭터로 들어간다)
    private void openCharacter() {
        int before = CharacterDialog.saved();
        int chosen = CharacterDialog.choose(this, before);
        if (chosen == before) return;
        Settings.set(Settings.CHARACTER, chosen);
        connection.send(Protocol.CHARACTER, String.valueOf(chosen));
        showCharacter();
    }

    // 환영 문구 옆에 내 캐릭터를 보여 준다
    private void showCharacter() {
        lblWelcome.setIcon(Images.icon("char" + CharacterDialog.saved() + "_idle", 2));
    }

    // 창을 연 뒤 요청한다. 응답은 창이 열려 있는 동안 onMessage로 와서 창에 채워진다
    private void openRanking() {
        rankingDialog = new RankingDialog(this);
        connection.send(Protocol.RANKING);
        rankingDialog.setVisible(true); // 모달 창이라 닫힐 때까지 여기서 기다린다
        rankingDialog = null;
    }

    public void exitApp() {
        connection.close();
        System.exit(0);
    }

    @Override
    public void onMessage(String cmd, String body) {
        switch (cmd) {
            case Protocol.RANKING -> {
                if (rankingDialog != null) rankingDialog.showRanking(body, username);
            }
            default -> { } // 방 목록 등은 로비에서 받는다
        }
    }

    @Override
    public void onDisconnected() {
        Theme.message(this, "연결 끊김", "서버와 연결이 끊어졌습니다.", true);
        exitApp();
    }
}

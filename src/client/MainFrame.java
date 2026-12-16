package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.Timer;

/**
 * 메인 화면. 로그인하면 처음 나오는 화면이다.
 * 왼쪽에 게임 이름, 오른쪽 위에 내 캐릭터와 전적, 그 아래 [게임 시작]과 랭킹, 게임 방법, 설정, 종료 메뉴가 있다.
 * 로비에서 [메인으로]를 누르면 다시 이 화면으로 돌아오고, 전적을 새로 받아 온다.
 */
public class MainFrame extends JFrame implements ServerConnection.MessageListener {
    private final ServerConnection connection;
    private final String username;
    private final CharacterView characterView = new CharacterView();
    private final JLabel lblRecord = Theme.label("전적 불러오는 중...", Theme.BODY_BOLD, Theme.ACCENT);
    private final JLabel lblRank = Theme.label(" ", Theme.BODY, Theme.TEXT_MUTED);
    private LobbyFrame lobby;              // 처음 [게임 시작]을 누를 때 만든다
    private RankingDialog rankingDialog;   // 랭킹 창이 열려 있는 동안 서버 응답을 넘겨준다

    public MainFrame(ServerConnection connection, String username) {
        this.connection = connection;
        this.username = username;

        setTitle("끝장 (" + username + ")");
        setSize(900, 600);
        setLocationRelativeTo(null);
        setResizable(false);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exitApp();
            }
        });

        JPanel root = new Theme.BackgroundPanel(new BorderLayout(36, 0), true);
        root.setBorder(BorderFactory.createEmptyBorder(30, 40, 120, 40)); // 아래는 무대 바닥 그림이 보이게 비워 둔다
        setContentPane(root);

        root.add(buildTitle(), BorderLayout.WEST);
        root.add(buildRight(), BorderLayout.CENTER);
        requestRecord();
    }

    // 왼쪽: 폭탄 그림과 게임 이름
    private JPanel buildTitle() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);
        panel.setPreferredSize(new Dimension(300, 0));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = GridBagConstraints.RELATIVE;

        panel.add(new BombLogo(150), c);
        JLabel title = Theme.label("끝장", Theme.LOGO.deriveFont(80f), Theme.PRIMARY);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(title, c);
        c.insets = new Insets(4, 0, 0, 0);
        panel.add(Theme.label("폭탄 돌리기 끝말잇기", Theme.HEADING.deriveFont(18f), Theme.ACCENT), c);
        c.insets = new Insets(8, 0, 0, 0);
        panel.add(Theme.label("2~4인 온라인 대전", Theme.BODY, Theme.TEXT_MUTED), c);
        return panel;
    }

    // 오른쪽: 내 정보 카드, 게임 시작, 나머지 메뉴
    private JPanel buildRight() {
        JPanel right = new JPanel(new GridBagLayout());
        right.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = GridBagConstraints.RELATIVE;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 16, 0);
        right.add(buildProfile(), c);

        Theme.RoundButton start = menuButton("게임 시작", Theme.PRIMARY, this::openLobby);
        start.setFont(Theme.TITLE.deriveFont(30f));
        start.setIcon(Images.icon("bomb", 3));
        start.setIconTextGap(18);
        start.setPreferredSize(new Dimension(0, 92));
        right.add(start, c);

        JPanel menu = new JPanel(new GridLayout(1, 4, 10, 0));
        menu.setOpaque(false);
        menu.setPreferredSize(new Dimension(0, 58));
        menu.add(menuButton("랭킹", Theme.NEUTRAL, this::openRanking));
        menu.add(menuButton("게임 방법", Theme.NEUTRAL, () -> new HelpDialog(this).setVisible(true)));
        menu.add(menuButton("설정", Theme.NEUTRAL, () -> new SettingsDialog(this).setVisible(true)));
        menu.add(menuButton("종료", Theme.DANGER, this::exitApp));
        c.insets = new Insets(0, 0, 0, 0);
        right.add(menu, c);
        return right;
    }

    // 내 캐릭터, 닉네임, 전적, [캐릭터 바꾸기]
    private JPanel buildProfile() {
        JPanel card = Theme.card();
        card.setLayout(new BorderLayout(18, 0));
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 18));
        card.add(characterView, BorderLayout.WEST);

        JPanel texts = new JPanel(new GridLayout(3, 1, 0, 2));
        texts.setOpaque(false);
        texts.add(Theme.label(username, Theme.TITLE.deriveFont(26f), Theme.TEXT));
        texts.add(lblRecord);
        texts.add(lblRank);
        card.add(texts, BorderLayout.CENTER);

        Theme.RoundButton change = Theme.button("캐릭터 바꾸기", Theme.NEUTRAL);
        change.setPreferredSize(new Dimension(130, 44));
        change.addActionListener(e -> openCharacter());
        JPanel side = new JPanel(new GridBagLayout()); // 버튼을 세로 가운데에 둔다
        side.setOpaque(false);
        side.add(change);
        card.add(side, BorderLayout.EAST);
        return card;
    }

    private static Theme.RoundButton menuButton(String text, Color color, Runnable action) {
        Theme.RoundButton b = Theme.button(text, color);
        b.setFont(Theme.HEADING.deriveFont(17f));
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

    // 로비에서 [메인으로]를 눌렀을 때. 그사이 게임을 했을 수 있으니 전적을 다시 받는다
    public void returnToMain() {
        connection.setListener(this);
        requestRecord();
        setVisible(true);
    }

    // 캐릭터를 고르면 저장하고 서버에 알린다 (다음 접속 때도 같은 캐릭터로 들어간다)
    private void openCharacter() {
        int before = CharacterDialog.saved();
        int chosen = CharacterDialog.choose(this, before);
        if (chosen == before) return;
        Settings.set(Settings.CHARACTER, chosen);
        connection.send(Protocol.CHARACTER, String.valueOf(chosen));
        characterView.repaint();
    }

    // 내 전적은 랭킹 응답에 같이 들어 있다
    private void requestRecord() {
        connection.send(Protocol.RANKING);
    }

    // 창을 연 뒤 요청한다. 응답은 창이 열려 있는 동안 onMessage로 와서 창에 채워진다
    private void openRanking() {
        rankingDialog = new RankingDialog(this);
        requestRecord();
        rankingDialog.setVisible(true); // 모달 창이라 닫힐 때까지 여기서 기다린다
        rankingDialog = null;
    }

    // RANKING 본문: 내순위|내승|내패|...
    private void showRecord(String body) {
        String[] f = body.split("\\|", 4);
        if (f.length < 3) return;
        try {
            int rank = Integer.parseInt(f[0]), win = Integer.parseInt(f[1]), lose = Integer.parseInt(f[2]);
            if (rank == 0) {
                lblRecord.setText("아직 전적이 없습니다");
                lblRank.setText("한 판을 끝까지 하면 기록됩니다");
            } else {
                lblRecord.setText(win + "승 " + lose + "패  ·  승률 " + Math.round(win * 100.0 / (win + lose)) + "%");
                lblRank.setText("랭킹 " + rank + "위");
            }
        } catch (NumberFormatException e) {
            lblRecord.setText("전적을 불러오지 못했습니다");
        }
    }

    public void exitApp() {
        connection.close();
        System.exit(0);
    }

    @Override
    public void onMessage(String cmd, String body) {
        switch (cmd) {
            case Protocol.RANKING -> {
                showRecord(body);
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

    /** 내 캐릭터가 발판 위에서 숨 쉬듯 살짝 들썩이는 그림 */
    private static class CharacterView extends JComponent {
        private static final int SCALE = 4;
        private final Timer frameTimer = new Timer(120, e -> repaint());

        CharacterView() {
            setPreferredSize(new Dimension(120, 120));
            setOpaque(false);
        }

        @Override
        public void addNotify() {
            super.addNotify();
            frameTimer.start();
        }

        @Override
        public void removeNotify() {
            frameTimer.stop();
            super.removeNotify();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g);
            int w = getWidth(), h = getHeight();
            Theme.pixelBox(g2, 6, h - 22, w - 12, 16, Theme.SURFACE_LIGHT, false); // 발판
            String name = "char" + CharacterDialog.saved() + "_idle";
            BufferedImage img = Images.get(name, SCALE);
            if (img != null) {
                int bob = (System.currentTimeMillis() / 500) % 2 == 0 ? 0 : SCALE;
                g2.drawImage(img, (w - img.getWidth()) / 2, h - 16 - img.getHeight() + bob, null);
            }
            g2.dispose();
        }
    }
}

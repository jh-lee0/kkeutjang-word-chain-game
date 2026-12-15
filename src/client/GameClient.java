package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/**
 * 게임 방 화면 (가로형). 왼쪽은 게임판, 오른쪽은 채팅.
 * 서버 메시지는 ServerConnection이 EDT에서 onMessage로 넘겨 주므로 여기서 바로 화면을 바꿔도 안전하다.
 */
public class GameClient extends JFrame implements ServerConnection.MessageListener {
    private static final int MAX_PLAYERS = 4;
    private static final int CHAIN_LENGTH = 6; // 화면에 보여 줄 최근 단어 수

    private final ServerConnection connection;
    private final LobbyFrame lobby;
    private final String username;
    private final int turnTimeLimit;
    private final int startHp;

    // 게임 상태 (서버 메시지로만 바뀐다)
    private final List<String> players = new ArrayList<>();      // 방 참가자 (0번이 방장)
    private final Map<String, Integer> hpMap = new HashMap<>();   // 이름 → 체력
    private final List<String> wordChain = new ArrayList<>();     // 이번 판에 이어진 단어
    private String currentTurn = "";
    private boolean gameRunning = false;

    // 게임판
    private final JLabel lblWord = Theme.label("대기 중", Theme.WORD, Theme.TEXT);
    private final JLabel lblHint = Theme.label("방장이 시작하면 게임이 시작됩니다", Theme.BODY, Theme.TEXT_MUTED);
    private final JProgressBar timerBar = new JProgressBar();
    private final PlayerCard[] cards = new PlayerCard[MAX_PLAYERS];
    private final JLabel lblChain = Theme.label(" ", Theme.BODY, Theme.TEXT_MUTED);
    private final JTextField txtWord = Theme.textField();
    private final JButton btnSubmit = Theme.button("제출", Theme.PRIMARY);
    private final JButton btnStart = Theme.button("게임 시작", Theme.SUCCESS);
    private final JLabel lblStatus = Theme.label(" ", Theme.BODY, Theme.DANGER);

    // 채팅
    private final JTextArea txtLog = new JTextArea();
    private final JTextField txtChat = Theme.textField();

    public GameClient(ServerConnection connection, LobbyFrame lobby, String username,
                      String roomTitle, int turnTimeLimit, int startHp, int maxPlayers) {
        this.connection = connection;
        this.lobby = lobby;
        this.username = username;
        this.turnTimeLimit = turnTimeLimit;
        this.startHp = startHp;

        setTitle("끝장 - " + roomTitle + " (" + username + ")");
        setSize(1040, 660);
        setMinimumSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                connection.send(Protocol.LEAVE_ROOM); // 창 닫기 = 방 나가기 → 로비로 돌아감
            }
        });

        JPanel root = new JPanel(new BorderLayout(14, 14));
        root.setBackground(Theme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        setContentPane(root);

        root.add(buildTopBar(roomTitle, maxPlayers), BorderLayout.NORTH);
        root.add(buildBoard(), BorderLayout.CENTER);
        root.add(buildChatPanel(), BorderLayout.EAST);

        updateControls();
    }

    // ===== 화면 구성 =====

    private JPanel buildTopBar(String roomTitle, int maxPlayers) {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);

        JLabel title = Theme.label(roomTitle, Theme.HEADING, Theme.TEXT);
        JLabel info = Theme.label(CreateRoomDialog.difficultyName(turnTimeLimit) + "  ·  체력 " + startHp
                + "  ·  최대 " + maxPlayers + "명", Theme.BODY, Theme.TEXT_MUTED);
        JPanel left = new JPanel(new GridLayout(2, 1));
        left.setOpaque(false);
        left.add(title);
        left.add(info);
        bar.add(left, BorderLayout.WEST);

        JButton btnLeave = Theme.button("나가기", Theme.DANGER);
        btnLeave.setPreferredSize(new Dimension(100, 36));
        btnLeave.addActionListener(e -> connection.send(Protocol.LEAVE_ROOM));
        JPanel right = new JPanel();
        right.setOpaque(false);
        right.add(btnLeave);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private JPanel buildBoard() {
        JPanel board = new JPanel(new BorderLayout(0, 14));
        board.setOpaque(false);

        // 제시어 + 타이머
        JPanel promptCard = Theme.card();
        promptCard.setLayout(new BorderLayout(0, 8));
        lblWord.setHorizontalAlignment(SwingConstants.CENTER);
        lblHint.setHorizontalAlignment(SwingConstants.CENTER);
        timerBar.setMaximum(turnTimeLimit);
        timerBar.setValue(turnTimeLimit);
        timerBar.setStringPainted(true);
        timerBar.setString(turnTimeLimit + "초");
        timerBar.setFont(Theme.BODY_BOLD);
        timerBar.setForeground(Theme.PRIMARY);
        timerBar.setPreferredSize(new Dimension(0, 24));
        promptCard.add(lblWord, BorderLayout.NORTH);
        promptCard.add(lblHint, BorderLayout.CENTER);
        promptCard.add(timerBar, BorderLayout.SOUTH);
        board.add(promptCard, BorderLayout.NORTH);

        // 참가자 카드 4장
        JPanel cardRow = new JPanel(new GridLayout(1, MAX_PLAYERS, 10, 0));
        cardRow.setOpaque(false);
        for (int i = 0; i < MAX_PLAYERS; i++) {
            cards[i] = new PlayerCard();
            cardRow.add(cards[i]);
        }
        board.add(cardRow, BorderLayout.CENTER);

        // 이어진 단어 + 단어 입력
        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));

        JPanel chainCard = Theme.card();
        chainCard.setLayout(new BorderLayout());
        chainCard.add(Theme.label("이어진 단어", Theme.BODY_BOLD, Theme.TEXT), BorderLayout.WEST);
        lblChain.setHorizontalAlignment(SwingConstants.RIGHT);
        chainCard.add(lblChain, BorderLayout.CENTER);
        bottom.add(chainCard);

        JPanel inputRow = new JPanel(new BorderLayout(8, 0));
        inputRow.setOpaque(false);
        inputRow.setBorder(BorderFactory.createEmptyBorder(10, 0, 4, 0));
        txtWord.setFont(Theme.HEADING);
        btnSubmit.setPreferredSize(new Dimension(90, 44));
        btnStart.setPreferredSize(new Dimension(110, 44));
        inputRow.add(txtWord, BorderLayout.CENTER);
        JPanel inputButtons = new JPanel(new GridLayout(1, 2, 8, 0));
        inputButtons.setOpaque(false);
        inputButtons.add(btnSubmit);
        inputButtons.add(btnStart);
        inputRow.add(inputButtons, BorderLayout.EAST);
        bottom.add(inputRow);
        bottom.add(lblStatus);
        board.add(bottom, BorderLayout.SOUTH);

        ActionListener submit = e -> submitWord();
        txtWord.addActionListener(submit);
        btnSubmit.addActionListener(submit);
        btnStart.addActionListener(e -> connection.send(Protocol.START));
        return board;
    }

    private JPanel buildChatPanel() {
        JPanel chat = Theme.card();
        chat.setLayout(new BorderLayout(0, 8));
        chat.setPreferredSize(new Dimension(300, 0));
        chat.add(Theme.label("채팅", Theme.BODY_BOLD, Theme.TEXT), BorderLayout.NORTH);

        txtLog.setEditable(false);
        txtLog.setLineWrap(true);
        txtLog.setWrapStyleWord(true);
        txtLog.setFont(Theme.BODY);
        JScrollPane scroll = new JScrollPane(txtLog);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        chat.add(scroll, BorderLayout.CENTER);

        txtChat.addActionListener(e -> sendChat());
        txtChat.setToolTipText("채팅 입력 후 Enter");
        chat.add(txtChat, BorderLayout.SOUTH);
        return chat;
    }

    // ===== 사용자 입력 =====

    private void submitWord() {
        String word = txtWord.getText().trim();
        if (word.isEmpty()) return;
        connection.send(Protocol.WORD, word);
        txtWord.setText("");
    }

    private void sendChat() {
        String text = txtChat.getText().trim();
        if (text.isEmpty()) return;
        connection.send(Protocol.CHAT, text);
        txtChat.setText("");
    }

    // ===== 서버 메시지 처리 =====

    @Override
    public void onMessage(String cmd, String body) {
        switch (cmd) {
            case Protocol.CHAT -> appendLog(body);
            case Protocol.PLAYERS -> onPlayers(body);
            case Protocol.HP -> onHp(body);
            case Protocol.TURN -> onTurn(body);
            case Protocol.TIME -> onTime(body);
            case Protocol.RESULT -> onResult(body);
            case Protocol.GAME_OVER -> onGameOver(body);
            case Protocol.ROOM_LEFT -> {
                dispose();
                lobby.returnToLobby();
            }
            default -> { } // ROOM_LIST 등 로비용 메시지는 무시
        }
    }

    @Override
    public void onDisconnected() {
        JOptionPane.showMessageDialog(this, "서버와 연결이 끊어졌습니다.", "연결 끊김", JOptionPane.ERROR_MESSAGE);
        lobby.exitApp();
    }

    // PLAYERS|이름1,이름2,...
    private void onPlayers(String body) {
        players.clear();
        for (String name : body.split(",")) {
            if (!name.isEmpty()) players.add(name);
        }
        hpMap.keySet().retainAll(players);
        for (String name : players) {
            hpMap.putIfAbsent(name, startHp);
        }
        refreshCards();
        updateControls();
    }

    // HP|이름|체력
    private void onHp(String body) {
        String[] f = body.split("\\|");
        if (f.length < 2) return;
        hpMap.put(f[0], Integer.parseInt(f[1]));
        refreshCards();
    }

    // TURN|이름
    private void onTurn(String name) {
        if (!gameRunning) {
            // 게임 시작 후 첫 턴: 이전 판 기록을 지운다
            gameRunning = true;
            wordChain.clear();
            lblChain.setText(" ");
            lblWord.setText("첫 단어");
        }
        currentTurn = name;
        lblStatus.setText(" ");
        boolean myTurn = name.equals(username);
        String rule = nextLetterRule();
        lblHint.setText(myTurn ? "내 차례! " + rule : name + "님의 차례 · " + rule);
        lblHint.setForeground(myTurn ? Theme.PRIMARY : Theme.TEXT_MUTED);
        refreshCards();
        updateControls();
        if (myTurn) txtWord.requestFocusInWindow();
    }

    // TIME|남은초
    private void onTime(String body) {
        int sec = Integer.parseInt(body);
        timerBar.setValue(sec);
        timerBar.setString(sec + "초");
        // 남은 시간이 1/3 이하면 빨간색 경고
        timerBar.setForeground(sec * 3 <= turnTimeLimit ? Theme.DANGER : Theme.PRIMARY);
    }

    // RESULT|OK|이름|단어  또는  RESULT|FAIL|이유
    private void onResult(String body) {
        String[] f = body.split("\\|", 3);
        if (f[0].equals("OK") && f.length >= 3) {
            String word = f[2];
            wordChain.add(word);
            lblWord.setText(word);
            lblChain.setText(formatChain());
            appendLog("[정답] " + f[1] + ": " + word);
        } else if (f.length >= 2) {
            lblStatus.setText(f[1]);
        }
    }

    // GAME_OVER|승자
    private void onGameOver(String winner) {
        gameRunning = false;
        currentTurn = "";
        lblWord.setText("승자: " + winner);
        lblHint.setText(winner.equals(username) ? "축하합니다! 최후의 1인입니다" : "게임이 끝났습니다");
        lblHint.setForeground(Theme.ACCENT);
        timerBar.setValue(0);
        timerBar.setString("게임 종료");
        refreshCards();
        updateControls();
    }

    // ===== 화면 갱신 =====

    // 내 차례일 때만 단어 입력, 방장이고 대기 중일 때만 시작 버튼
    private void updateControls() {
        boolean myTurn = gameRunning && currentTurn.equals(username);
        txtWord.setEnabled(myTurn);
        btnSubmit.setEnabled(myTurn);

        boolean isOwner = !players.isEmpty() && players.get(0).equals(username);
        btnStart.setVisible(isOwner);
        btnStart.setEnabled(isOwner && !gameRunning && players.size() >= 2);
    }

    private void refreshCards() {
        for (int i = 0; i < MAX_PLAYERS; i++) {
            if (i < players.size()) {
                String name = players.get(i);
                cards[i].show(name, i == 0, name.equals(username), hpMap.getOrDefault(name, startHp),
                        startHp, gameRunning && name.equals(currentTurn));
            } else {
                cards[i].showEmpty();
            }
        }
    }

    // 다음 사람이 지켜야 할 규칙: 첫 단어면 자유, 아니면 마지막 단어의 끝 글자로 시작
    private String nextLetterRule() {
        if (wordChain.isEmpty()) return "아무 단어로 시작하세요";
        String last = wordChain.get(wordChain.size() - 1);
        return "'" + last.charAt(last.length() - 1) + "'(으)로 시작하는 단어";
    }

    // 최근 단어 몇 개만 "사과 → 과자 → 자동차" 형태로
    private String formatChain() {
        int from = Math.max(0, wordChain.size() - CHAIN_LENGTH);
        String prefix = from > 0 ? "… → " : "";
        return prefix + String.join(" → ", wordChain.subList(from, wordChain.size()));
    }

    private void appendLog(String msg) {
        txtLog.append(msg + "\n");
        txtLog.setCaretPosition(txtLog.getDocument().getLength());
    }

    /** 참가자 한 명을 보여 주는 카드: 이름, 방장/나 표시, 하트, 상태 */
    private static class PlayerCard extends JPanel {
        private final JLabel lblName = Theme.label("", Theme.HEADING, Theme.TEXT);
        private final JLabel lblRole = Theme.label("", Theme.BODY, Theme.TEXT_MUTED);
        private final JLabel lblHearts = Theme.label("", Theme.HEADING, Theme.DANGER);
        private final JLabel lblState = Theme.label("", Theme.BODY_BOLD, Theme.TEXT_MUTED);

        PlayerCard() {
            setLayout(new GridLayout(4, 1, 0, 2));
            for (JLabel l : new JLabel[]{lblName, lblRole, lblHearts, lblState}) {
                l.setHorizontalAlignment(SwingConstants.CENTER);
                add(l);
            }
            showEmpty();
        }

        void show(String name, boolean owner, boolean me, int hp, int maxHp, boolean turn) {
            lblName.setText(name);
            lblRole.setText(owner ? (me ? "방장 · 나" : "방장") : (me ? "나" : " "));

            boolean out = hp <= 0;
            lblHearts.setText(out ? " " : "♥".repeat(hp) + "♡".repeat(Math.max(0, maxHp - hp)));
            lblState.setText(out ? "탈락" : turn ? "차례!" : " ");
            lblState.setForeground(out ? Theme.TEXT_MUTED : Theme.ACCENT);

            Color background = out ? Theme.DISABLED : turn ? Theme.ACCENT_LIGHT : Theme.SURFACE;
            setBackground(background);
            setBorder(Theme.cardBorder(turn ? Theme.ACCENT : Theme.BORDER, turn ? 3 : 1));
            lblName.setForeground(out ? Theme.TEXT_MUTED : Theme.TEXT);
        }

        void showEmpty() {
            lblName.setText("빈 자리");
            lblName.setForeground(Theme.TEXT_MUTED);
            lblRole.setText(" ");
            lblHearts.setText(" ");
            lblState.setText(" ");
            setBackground(Theme.BACKGROUND);
            setBorder(Theme.cardBorder(Theme.BORDER, 1));
        }
    }
}

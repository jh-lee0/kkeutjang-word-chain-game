package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.Timer;

/**
 * 게임 방 화면. 가운데는 게임판(GameBoard), 아래는 단어 입력과 아이템, 오른쪽은 채팅.
 * 서버 메시지는 ServerConnection이 EDT에서 onMessage로 넘겨 주므로 여기서 바로 화면을 바꿔도 안전하다.
 */
public class GameClient extends JFrame implements ServerConnection.MessageListener {
    private static final int CHAIN_LENGTH = 4; // 화면에 보여 줄 최근 단어 수
    private static final String[] ITEM_TYPES = {Protocol.ITEM_HEAL, Protocol.ITEM_HINT, Protocol.ITEM_HALVE};

    private final ServerConnection connection;
    private final LobbyFrame lobby;
    private final String username;
    private final int turnTimeLimit;
    private final int startHp;

    // 게임 상태 (서버 메시지로만 바뀐다)
    private final List<String> players = new ArrayList<>();      // 방 참가자 (0번이 방장)
    private final Map<String, Integer> hpMap = new HashMap<>();   // 이름 → 체력
    private final Map<String, Integer> characterMap = new HashMap<>(); // 이름 → 고른 캐릭터 번호
    private final Set<String> readySet = new HashSet<>();           // [준비]를 누른 참가자
    private final List<String> wordChain = new ArrayList<>();     // 이번 판에 이어진 단어
    private String currentTurn = "";
    private boolean gameRunning = false;
    private boolean showingResult = false; // 게임이 끝난 뒤 다음 판 준비 전까지 "게임 종료" 표시를 유지
    private String myItem = Protocol.ITEM_HEAL;
    private boolean itemUsed = false;

    // 화면
    private final GameBoard board;
    private final JLabel lblChain = Theme.label(" ", Theme.BODY_BOLD, Theme.TEXT);
    private final JTextField txtWord = Theme.textField();
    private final JButton btnSubmit = Theme.button("제출", Theme.PRIMARY);
    private final Theme.RoundButton btnStart = Theme.button("게임 시작", Theme.SUCCESS); // 참가자에게는 [준비] 버튼
    private final Theme.RoundButton[] itemButtons = new Theme.RoundButton[ITEM_TYPES.length];
    private final JLabel lblItemInfo = Theme.label(" ", Theme.BODY, Theme.TEXT_MUTED);
    private final JLabel lblItemDesc = Theme.label(" ", Theme.BODY, Theme.ACCENT);   // 아이템 효과 설명
    private final JLabel lblStatus = Theme.label(" ", Theme.BODY_BOLD, Theme.DANGER);
    private final JTextArea txtLog = new JTextArea();
    private final JTextField txtChat = Theme.textField();

    public GameClient(ServerConnection connection, LobbyFrame lobby, String username,
                      String roomTitle, int turnTimeLimit, int startHp, int maxPlayers) {
        this.connection = connection;
        this.lobby = lobby;
        this.username = username;
        this.turnTimeLimit = turnTimeLimit;
        this.startHp = startHp;
        this.board = new GameBoard(turnTimeLimit, startHp);

        setTitle("끝장 - " + roomTitle + " (" + username + ")");
        setSize(1120, 760);
        setMinimumSize(new Dimension(760, 600)); // 화면을 반으로 나눠 두 창을 나란히 띄울 수 있게
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                connection.send(Protocol.LEAVE_ROOM); // 창 닫기 = 방 나가기 → 로비로 돌아감
            }
        });

        JPanel root = new Theme.BackgroundPanel(new BorderLayout(14, 12));
        root.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        setContentPane(root);

        // 위: 게임판 / 아래: 왼쪽 채팅, 오른쪽 단어 입력과 아이템
        JPanel bottom = new JPanel(new BorderLayout(12, 0));
        bottom.setOpaque(false);
        bottom.setPreferredSize(new Dimension(0, 214));
        bottom.add(buildChatPanel(), BorderLayout.CENTER);
        bottom.add(buildControls(), BorderLayout.EAST);

        root.add(buildTopBar(roomTitle, maxPlayers), BorderLayout.NORTH);
        root.add(board, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);

        showWaitingHeader();
        refreshBoard();
        updateControls();
    }

    // ===== 화면 구성 =====

    private JPanel buildTopBar(String roomTitle, int maxPlayers) {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);

        JLabel title = Theme.label(roomTitle, Theme.HEADING.deriveFont(20f), Theme.TEXT);
        JLabel info = Theme.label(CreateRoomDialog.difficultyName(turnTimeLimit) + "   체력 " + startHp
                + "   최대 " + maxPlayers + "명", Theme.BODY, Theme.TEXT_MUTED);
        JPanel left = new JPanel(new GridLayout(2, 1));
        left.setOpaque(false);
        left.add(title);
        left.add(info);
        bar.add(left, BorderLayout.WEST);

        Theme.RoundButton btnSound = Theme.button(soundText(), Theme.NEUTRAL);
        btnSound.setPreferredSize(new Dimension(96, 36));
        // 게임 중 빠르게 끄고 켜는 버튼: 효과음과 배경음을 함께 바꾼다 (따로 조절은 메인 화면의 설정에서)
        btnSound.addActionListener(e -> {
            boolean on = !soundOn();
            Sound.setEnabled(on);
            Music.setEnabled(on);
            btnSound.setText(soundText());
        });
        JButton btnLeave = Theme.button("나가기", Theme.DANGER);
        btnLeave.setPreferredSize(new Dimension(96, 36));
        btnLeave.addActionListener(e -> connection.send(Protocol.LEAVE_ROOM));

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        right.setOpaque(false);
        right.add(btnSound);
        right.add(btnLeave);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private static boolean soundOn() {
        return Sound.isEnabled() || Music.isEnabled();
    }

    private static String soundText() {
        return soundOn() ? "소리 켬" : "소리 끔";
    }

    // 게임판 아래: 이어진 단어, 단어 입력, 아이템
    private JPanel buildControls() {
        JPanel controls = Theme.card();
        controls.setLayout(new BorderLayout(0, 8));
        controls.setPreferredSize(new Dimension(510, 0));

        JPanel chainCard = new JPanel(new BorderLayout(12, 0));
        chainCard.setOpaque(false);
        chainCard.add(Theme.label("이어진 단어", Theme.BODY_BOLD, Theme.PRIMARY), BorderLayout.WEST);
        chainCard.add(lblChain, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(chainCard, BorderLayout.NORTH);
        controls.add(top, BorderLayout.NORTH);

        JPanel inputRow = new JPanel(new BorderLayout(8, 0));
        inputRow.setOpaque(false);
        txtWord.setFont(Theme.HEADING.deriveFont(18f));
        txtWord.setPreferredSize(new Dimension(0, 46));
        txtWord.setToolTipText("내 차례에 단어를 입력하고 Enter");
        btnSubmit.setPreferredSize(new Dimension(90, 46));
        btnStart.setPreferredSize(new Dimension(110, 46));
        inputRow.add(txtWord, BorderLayout.CENTER);
        JPanel inputButtons = new JPanel(new GridLayout(1, 2, 8, 0));
        inputButtons.setOpaque(false);
        inputButtons.add(btnSubmit);
        inputButtons.add(btnStart);
        inputRow.add(inputButtons, BorderLayout.EAST);
        top.add(inputRow, BorderLayout.CENTER);

        JPanel itemRow = new JPanel(new BorderLayout(0, 6));
        itemRow.setOpaque(false);
        JPanel itemButtonsPanel = new JPanel(new GridLayout(1, ITEM_TYPES.length, 8, 0));
        itemButtonsPanel.setOpaque(false);
        for (int i = 0; i < ITEM_TYPES.length; i++) {
            String type = ITEM_TYPES[i];
            Theme.RoundButton b = Theme.button(Items.name(type), Theme.NEUTRAL);
            b.setIcon(Images.icon(type.toLowerCase(), 2));
            b.setIconTextGap(4);
            b.setToolTipText(Items.description(type));
            b.setPreferredSize(new Dimension(138, 40));
            b.addActionListener(e -> onItemButton(type));
            // 마우스를 올린 아이템의 설명을 미리 보여 주고, 내리면 내 아이템 설명으로 돌아간다
            b.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    showItemDescription(type);
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    showItemDescription(myItem);
                }
            });
            itemButtons[i] = b;
            itemButtonsPanel.add(b);
        }
        itemRow.add(itemButtonsPanel, BorderLayout.NORTH);
        JPanel itemText = new JPanel(new GridLayout(3, 1));
        itemText.setOpaque(false);
        itemText.add(lblItemInfo);
        itemText.add(lblItemDesc);
        itemText.add(lblStatus);
        itemRow.add(itemText, BorderLayout.CENTER);
        controls.add(itemRow, BorderLayout.CENTER);

        btnSubmit.addActionListener(e -> submitWord());
        txtWord.addActionListener(e -> btnSubmit.doClick()); // Enter도 제출 버튼을 누른 것처럼
        // 방장에게는 [게임 시작], 다른 참가자에게는 [준비] / [준비 취소]
        btnStart.addActionListener(e -> connection.send(isOwner() ? Protocol.START : Protocol.READY));
        return controls;
    }

    private JPanel buildChatPanel() {
        JPanel chat = Theme.card();
        chat.setLayout(new BorderLayout(0, 8));
        chat.add(Theme.label("채팅", Theme.HEADING, Theme.TEXT), BorderLayout.NORTH);

        txtLog.setEditable(false);
        txtLog.setLineWrap(true);
        txtLog.setWrapStyleWord(true);
        txtLog.setFont(Theme.BODY);
        txtLog.setBackground(Theme.SURFACE_LIGHT);
        txtLog.setForeground(Theme.TEXT);
        txtLog.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        chat.add(Theme.scroll(txtLog), BorderLayout.CENTER);

        txtChat.setPreferredSize(new Dimension(0, 36));
        txtChat.addActionListener(e -> sendChat());
        txtChat.setToolTipText("채팅 입력 후 Enter (말풍선으로도 보입니다)");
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

    // 게임 전에는 아이템 고르기, 게임 중에는 고른 아이템 사용
    private void onItemButton(String type) {
        if (gameRunning) {
            connection.send(Protocol.ITEM_USE);
        } else {
            connection.send(Protocol.ITEM_SELECT, type);
        }
    }

    // ===== 서버 메시지 처리 =====

    @Override
    public void onMessage(String cmd, String body) {
        switch (cmd) {
            case Protocol.CHAT -> onChat(body);
            case Protocol.PLAYERS -> onPlayers(body);
            case Protocol.HP -> onHp(body);
            case Protocol.TURN -> onTurn(body);
            case Protocol.TIME -> onTime(body);
            case Protocol.RESULT -> onResult(body);
            case Protocol.GAME_OVER -> onGameOver(body);
            case Protocol.ITEM_SET -> {
                myItem = body;
                updateControls();
            }
            case Protocol.ITEM_USED -> onItemUsed(body);
            case Protocol.ITEM_FAIL -> {
                setStatus(body, Theme.DANGER);
                Sound.wrong();
            }
            case Protocol.HINT -> {
                setStatus("탐지기 결과: '" + body + "' (으)로 이어 갈 수 있습니다", Theme.INFO);
                board.setHint(body); // 내 차례가 끝날 때까지 게임판에 크게 보여 준다
            }
            case Protocol.ROOM_LEFT -> {
                Music.play(MusicTracks.menu()); // 게임 도중에 나와도 메뉴 곡으로
                lobby.returnToLobby(this); // 닫기 전에 이 창 자리를 넘겨준다
                dispose();
            }
            default -> { } // ROOM_LIST 등 로비용 메시지는 무시
        }
    }

    @Override
    public void onDisconnected() {
        Theme.message(this, "연결 끊김", "서버와 연결이 끊어졌습니다.", true);
        lobby.exitApp();
    }

    // 채팅은 채팅창에 쌓고, 참가자가 한 말이면 그 사람 자리 위에 말풍선도 띄운다 ("이름: 내용")
    private void onChat(String body) {
        appendLog(body);
        if (body.startsWith("[입장]")) Sound.join();       // 누가 들어오면 띵동 (방을 만든 사람도 들을 수 있음)
        else if (body.startsWith("[퇴장]")) Sound.leave();
        String speaker = null;
        for (String name : players) {
            if (body.startsWith(name + ": ") && (speaker == null || name.length() > speaker.length())) {
                speaker = name; // 이름이 다른 이름의 앞부분과 겹칠 때는 더 긴 이름을 고른다
            }
        }
        if (speaker != null) {
            board.bubble(speaker, body.substring(speaker.length() + 2));
        }
    }

    // PLAYERS|이름1,이름2,...|캐릭터1,캐릭터2,...|준비1,준비2,...  (세 목록은 같은 순서, 준비는 1/0)
    private void onPlayers(String body) {
        String[] f = body.split("\\|");
        String[] names = f[0].split(",");
        String[] chars = f.length > 1 ? f[1].split(",") : new String[0];
        String[] ready = f.length > 2 ? f[2].split(",") : new String[0];
        players.clear();
        characterMap.clear();
        readySet.clear();
        for (int i = 0; i < names.length; i++) {
            if (names[i].isEmpty()) continue;
            players.add(names[i]);
            if (i < ready.length && ready[i].equals("1")) readySet.add(names[i]);
            try {
                characterMap.put(names[i], Integer.parseInt(chars[i]));
            } catch (ArrayIndexOutOfBoundsException | NumberFormatException e) {
                characterMap.put(names[i], i % Protocol.CHARACTER_COUNT); // 없으면 자리 순서대로
            }
        }
        hpMap.keySet().retainAll(players);
        for (String name : players) {
            hpMap.putIfAbsent(name, startHp);
        }
        // 게임 종료 직후 서버가 명단을 다시 보내도, 아무도 준비하지 않았으면 결과 표시를 덮어쓰지 않는다
        if (!gameRunning && !(showingResult && readySet.isEmpty())) {
            showingResult = false;
            showWaitingHeader();
        }
        refreshBoard();
        updateControls();
    }

    // HP|이름|체력. 게임 중에 줄면 폭발 표시 (늘어나는 건 해체 키트뿐이라 아이템 사용 때 "체력 +1"로 보여 준다)
    private void onHp(String body) {
        String[] f = body.split("\\|");
        if (f.length < 2) return;
        String name = f[0];
        int hp = Integer.parseInt(f[1]);
        int before = hpMap.getOrDefault(name, startHp);
        hpMap.put(name, hp);

        if (gameRunning && hp < before) {
            board.explode(name);
            board.popup(name, hp <= 0 ? "탈락!" : "-1", Theme.DANGER);
            Sound.boom();
        }
        refreshBoard();
        updateControls();
    }

    // TURN|이름
    private void onTurn(String name) {
        boolean firstTurn = !gameRunning;
        if (firstTurn) {
            // 게임 시작 후 첫 턴: 이전 판 기록을 지운다
            gameRunning = true;
            showingResult = false;
            itemUsed = false;
            Music.play(MusicTracks.game());
            wordChain.clear();
            lblChain.setText(" ");
        }
        currentTurn = name;
        setStatus(" ", Theme.DANGER);
        board.setHint(null); // 탐지기 결과는 그 차례에만 쓸 수 있다
        boolean myTurn = name.equals(username);
        String rule = nextLetterRule();
        String lastWord = wordChain.isEmpty() ? "첫 단어" : wordChain.get(wordChain.size() - 1);
        board.setHeader(lastWord, !wordChain.isEmpty(),
                myTurn ? "내 차례!  " + rule : name + "님의 차례  ·  " + rule,
                myTurn ? Theme.PRIMARY : Theme.TEXT_MUTED);
        board.setTime(turnTimeLimit);
        refreshBoard();
        updateControls();
        // 시작 신호 또는 폭탄 던지는 소리, 내 차례면 폭탄을 받은 뒤 경보
        if (firstTurn) Sound.gameStart();
        else Sound.throwBomb();
        if (myTurn) {
            txtWord.requestFocusInWindow();
            Sound.myTurn(firstTurn ? 1000 : 480);
        }
    }

    // TIME|남은초. 3초부터 째깍 소리
    private void onTime(String body) {
        int sec = Integer.parseInt(body);
        board.setTime(sec);
        if (gameRunning && sec <= 3) Sound.tick(sec == 1);
    }

    // RESULT|OK|이름|단어  또는  RESULT|FAIL|이유
    private void onResult(String body) {
        String[] f = body.split("\\|", 3);
        if (f[0].equals("OK") && f.length >= 3) {
            wordChain.add(f[2]);
            lblChain.setText(formatChain());
            appendLog("[정답] " + f[1] + ": " + f[2]);
            board.popup(f[1], "통과!", Theme.SUCCESS);
            Sound.correct();
        } else if (f.length >= 2) {
            setStatus(f[1], Theme.DANGER);
            Sound.wrong();
        }
    }

    // GAME_OVER|승자
    private void onGameOver(String winner) {
        gameRunning = false;
        showingResult = true;
        currentTurn = "";
        board.setWinner(winner);
        board.setHint(null);
        board.setHeader("게임 종료", false,
                winner.equals(username) ? "축하합니다! 최후의 1인입니다" : "최후의 승자: " + winner, Theme.ACCENT);
        Sound.win();
        // 승리 소리가 묻히지 않게 배경음을 잠깐 멈췄다가 메뉴 곡으로 돌아간다
        Music.play(null);
        Timer back = new Timer(3000, e -> {
            if (!gameRunning) Music.play(MusicTracks.menu());
        });
        back.setRepeats(false);
        back.start();
        refreshBoard();
        updateControls();
    }

    // ITEM_USED|이름|종류
    private void onItemUsed(String body) {
        String[] f = body.split("\\|");
        if (f.length < 2) return;
        if (f[0].equals(username)) itemUsed = true;
        // 머리 위에는 아이템 이름 대신 효과를 띄운다 (누가 무엇을 썼는지는 채팅창에 남는다)
        switch (f[1]) {
            case Protocol.ITEM_HEAL -> board.popup(f[0], "체력 +1", Theme.SUCCESS);
            case Protocol.ITEM_HINT -> board.popup(f[0], "단어 탐지!", Theme.INFO);
            case Protocol.ITEM_HALVE -> {
                board.popup(f[0], "심지 싹둑!", Theme.ACCENT);
                if (!currentTurn.isEmpty()) board.popup(currentTurn, "시간 절반!", Theme.DANGER);
            }
            default -> { }
        }
        Sound.item();
        updateControls();
    }

    // ===== 화면 갱신 =====

    private boolean isOwner() {
        return !players.isEmpty() && players.get(0).equals(username);
    }

    // 방장을 뺀 참가자가 모두 준비했는지
    private boolean allReady() {
        return readySet.containsAll(players.subList(Math.min(1, players.size()), players.size()));
    }

    private void showWaitingHeader() {
        String sub;
        Color color = Theme.TEXT_MUTED;
        if (players.size() < 2) {
            sub = "다른 참가자를 기다리는 중입니다";
        } else if (isOwner()) {
            if (allReady()) {
                sub = "모두 준비됐습니다! [게임 시작]을 누르세요";
                color = Theme.SUCCESS;
            } else {
                sub = "참가자 준비를 기다리는 중입니다 (" + readySet.size() + "/" + (players.size() - 1) + "명 준비)";
            }
        } else if (readySet.contains(username)) {
            sub = "준비 완료! 방장이 시작하기를 기다리는 중입니다";
            color = Theme.SUCCESS;
        } else {
            sub = "아이템을 고르고 [준비]를 누르세요";
            color = Theme.ACCENT;
        }
        board.setHeader("대기 중", false, sub, color);
    }

    private void refreshBoard() {
        board.setPlayers(players, characterMap, hpMap, username);
        board.setReady(readySet);
        board.setState(currentTurn, gameRunning);
    }

    // 내 차례일 때만 단어 입력, 방장이고 대기 중일 때만 시작 버튼, 아이템은 상태에 따라
    private void updateControls() {
        boolean myTurn = gameRunning && currentTurn.equals(username);
        txtWord.setEnabled(myTurn);
        btnSubmit.setEnabled(myTurn);

        boolean amReady = readySet.contains(username);
        if (isOwner()) {
            btnStart.setText("게임 시작");
            btnStart.setColor(Theme.SUCCESS);
            btnStart.setEnabled(!gameRunning && players.size() >= 2 && allReady());
        } else {
            btnStart.setText(amReady ? "준비 취소" : "준비");
            btnStart.setColor(amReady ? Theme.NEUTRAL : Theme.SUCCESS);
            btnStart.setEnabled(!gameRunning);
        }

        boolean alive = hpMap.getOrDefault(username, startHp) > 0;
        for (int i = 0; i < ITEM_TYPES.length; i++) {
            boolean selected = ITEM_TYPES[i].equals(myItem);
            Theme.RoundButton b = itemButtons[i];
            b.setColor(selected ? Theme.PRIMARY : Theme.NEUTRAL);
            b.setOutline(selected && !(gameRunning && itemUsed) ? Theme.ACCENT : null);
            b.setEnabled(gameRunning ? selected && !itemUsed && alive : !amReady); // 준비한 뒤에는 아이템을 바꿀 수 없다
        }

        if (!gameRunning && amReady) lblItemInfo.setText("준비 완료. 아이템을 바꾸려면 [준비 취소]를 누르세요");
        else if (!gameRunning) lblItemInfo.setText("게임 전에 아이템 하나를 고르세요 (한 판에 한 번 사용)");
        else if (itemUsed) lblItemInfo.setText("이번 판의 아이템을 이미 사용했습니다.");
        else lblItemInfo.setText("[" + Items.name(myItem) + "] 버튼을 눌러 사용");
        showItemDescription(myItem);
    }

    // "심지 자르기: 상대의 남은 시간을 ..." 형태로 아이템 효과를 보여 준다
    private void showItemDescription(String type) {
        lblItemDesc.setText(Items.name(type) + ": " + Items.description(type));
    }

    private void setStatus(String text, Color color) {
        lblStatus.setText(text);
        lblStatus.setForeground(color);
    }

    // 다음 사람이 지켜야 할 규칙: 첫 단어면 자유, 아니면 마지막 단어의 끝 글자로 시작
    private String nextLetterRule() {
        if (wordChain.isEmpty()) return "아무 단어로 시작하세요";
        String last = wordChain.get(wordChain.size() - 1);
        return "'" + common.WordRule.startLetters(last.charAt(last.length() - 1)) + "'(으)로 시작하는 단어";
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
}

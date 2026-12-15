package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * 로비(대기실). 방 목록을 보여 주고, 방을 만들거나 골라 들어간다.
 * 방에 들어가면 이 창은 숨기고 게임 화면(GameClient)을 띄우며, 방에서 나오면 다시 보인다.
 */
public class LobbyFrame extends JFrame implements ServerConnection.MessageListener {
    private static final String[] COLUMNS = {"번호", "방 제목", "난이도", "체력", "인원", "상태"};

    private final ServerConnection connection;
    private String username = "";

    private final JLabel lblWelcome = Theme.label("접속 중...", Theme.BODY, Theme.TEXT_MUTED);
    private final DefaultTableModel tableModel = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false; // 표는 보기 전용
        }
    };
    private final JTable roomTable = new JTable(tableModel);

    public LobbyFrame(ServerConnection connection) {
        this.connection = connection;

        setTitle("끝장 - 로비");
        setSize(720, 520);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exitApp();
            }
        });

        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(Theme.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        setContentPane(root);

        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildRoomTable(), BorderLayout.CENTER);
        root.add(buildButtons(), BorderLayout.SOUTH);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(Theme.label("끝장 로비", Theme.TITLE, Theme.PRIMARY), BorderLayout.WEST);
        header.add(lblWelcome, BorderLayout.EAST);
        return header;
    }

    private JScrollPane buildRoomTable() {
        roomTable.setFont(Theme.BODY);
        roomTable.setRowHeight(34);
        roomTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        roomTable.getTableHeader().setFont(Theme.BODY_BOLD);
        roomTable.getTableHeader().setReorderingAllowed(false);
        roomTable.setShowVerticalLines(false);
        roomTable.setGridColor(Theme.BORDER);
        roomTable.getColumnModel().getColumn(0).setMaxWidth(60);
        roomTable.getColumnModel().getColumn(1).setPreferredWidth(240);

        // 방을 더블클릭하면 입장
        roomTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) joinSelectedRoom();
            }
        });

        JScrollPane scroll = new JScrollPane(roomTable);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.getViewport().setBackground(Theme.SURFACE);
        return scroll;
    }

    private JPanel buildButtons() {
        JButton btnRefresh = Theme.button("새로고침", Theme.TEXT_MUTED);
        JButton btnCreate = Theme.button("방 만들기", Theme.PRIMARY);
        JButton btnJoin = Theme.button("입장", Theme.SUCCESS);
        for (JButton b : new JButton[]{btnRefresh, btnCreate, btnJoin}) {
            b.setPreferredSize(new Dimension(110, 40));
        }

        btnRefresh.addActionListener(e -> connection.send(Protocol.ROOM_LIST));
        btnCreate.addActionListener(e -> openCreateRoomDialog());
        btnJoin.addActionListener(e -> joinSelectedRoom());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(btnRefresh);
        buttons.add(btnCreate);
        buttons.add(btnJoin);
        return buttons;
    }

    private void openCreateRoomDialog() {
        CreateRoomDialog dialog = new CreateRoomDialog(this, username);
        dialog.setVisible(true); // 모달 창이라 닫힐 때까지 여기서 기다린다
        if (dialog.isConfirmed()) {
            connection.send(Protocol.CREATE_ROOM, dialog.getRoomTitle(),
                    String.valueOf(dialog.getTimeLimit()),
                    String.valueOf(dialog.getStartHp()),
                    String.valueOf(dialog.getMaxPlayers()));
        }
    }

    private void joinSelectedRoom() {
        int row = roomTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "들어갈 방을 선택하세요.");
            return;
        }
        connection.send(Protocol.JOIN_ROOM, String.valueOf(tableModel.getValueAt(row, 0)));
    }

    // ROOM_LIST|번호,제목,제한시간,체력,인원,최대인원,게임중여부;...
    private void updateRoomList(String body) {
        tableModel.setRowCount(0);
        if (body.isEmpty()) return;

        for (String roomInfo : body.split(";")) {
            String[] f = roomInfo.split(",");
            if (f.length < 7) continue;
            boolean playing = Boolean.parseBoolean(f[6]);
            tableModel.addRow(new Object[]{
                    f[0],
                    f[1],
                    CreateRoomDialog.difficultyName(Integer.parseInt(f[2])),
                    "♥ " + f[3],
                    f[4] + " / " + f[5],
                    playing ? "게임 중" : "대기 중"
            });
        }
    }

    // ROOM_JOINED|번호|제목|제한시간|체력|최대인원 → 게임 화면으로 전환
    private void openGameRoom(String body) {
        String[] f = body.split("\\|");
        GameClient game = new GameClient(connection, this, username,
                f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]));
        connection.setListener(game); // 이후 서버 메시지는 게임 화면이 받는다
        game.setVisible(true);
        setVisible(false);
    }

    // 게임 화면에서 방을 나왔을 때 호출된다
    public void returnToLobby() {
        connection.setListener(this);
        setVisible(true);
        connection.send(Protocol.ROOM_LIST);
    }

    public void exitApp() {
        connection.close();
        System.exit(0);
    }

    @Override
    public void onMessage(String cmd, String body) {
        switch (cmd) {
            case Protocol.WELCOME -> {
                username = body; // 서버가 확정한 닉네임 (겹치면 번호가 붙어 올 수 있음)
                lblWelcome.setText(username + "님, 환영합니다");
                setTitle("끝장 - 로비 (" + username + ")");
            }
            case Protocol.ROOM_LIST -> updateRoomList(body);
            case Protocol.ROOM_JOINED -> openGameRoom(body);
            case Protocol.ROOM_FAIL -> JOptionPane.showMessageDialog(this, body, "알림", JOptionPane.WARNING_MESSAGE);
            default -> { } // 로비에서는 다른 메시지를 쓰지 않는다
        }
    }

    @Override
    public void onDisconnected() {
        JOptionPane.showMessageDialog(this, "서버와 연결이 끊어졌습니다.", "연결 끊김", JOptionPane.ERROR_MESSAGE);
        exitApp();
    }
}

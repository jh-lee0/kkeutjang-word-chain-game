package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

// 로비 (방 목록, 방 만들기, 입장)
public class LobbyFrame extends JFrame implements ServerConnection.MessageListener {
    private static final String[] COLUMNS = {"번호", "방 제목", "난이도", "체력", "인원", "상태"};

    private final ServerConnection connection;
    private final MainFrame main;
    private final String username;
    private final java.util.Set<String> knownRooms = new java.util.HashSet<>(); // 새 방이 생겼는지 확인하기 위해 기억해 두는 방 번호
    private boolean roomListLoaded = false;

    private final JLabel lblWelcome = Theme.label(" ", Theme.BODY, Theme.TEXT_MUTED);
    private final DefaultTableModel tableModel = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false; // 표는 보기만 가능
        }
    };
    private final JTable roomTable = new JTable(tableModel) {
        // 방이 하나도 없으면 표 가운데에 안내 문구
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getRowCount() > 0) return;
            Graphics2D g2 = Theme.smooth(g);
            g2.setFont(Theme.HEADING);
            g2.setColor(Theme.TEXT_MUTED);
            String text = "아직 방이 없습니다. [방 만들기]로 첫 방을 열어 보세요!";
            int tw = g2.getFontMetrics().stringWidth(text);
            g2.drawString(text, (getWidth() - tw) / 2, getHeight() / 2);
            g2.dispose();
        }
    };

    public LobbyFrame(ServerConnection connection, MainFrame main, String username) {
        this.connection = connection;
        this.main = main;
        this.username = username;

        setTitle("끝장 - 로비 (" + username + ")");
        lblWelcome.setText(username + "님, 환영합니다");
        setSize(820, 580);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                backToMain(); // 로비 창을 닫으면 프로그램을 끄지 않고 메인 화면으로
            }
        });

        JPanel root = new Theme.BackgroundPanel(new BorderLayout(0, 14), true);
        root.setBorder(BorderFactory.createEmptyBorder(14, 24, 20, 24));
        setContentPane(root);

        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildRoomTable(), BorderLayout.CENTER);
        root.add(buildButtons(), BorderLayout.SOUTH);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setOpaque(false);
        header.add(new BombLogo(76), BorderLayout.WEST);

        JPanel titles = new JPanel(new GridLayout(2, 1));
        titles.setOpaque(false);
        titles.add(Theme.label("끝장 로비", Theme.TITLE, Theme.PRIMARY));
        titles.add(Theme.label("방을 골라 들어가거나 새 방을 만드세요. 폭탄이 터지기 전에 단어를 넘기세요!",
                Theme.BODY, Theme.TEXT_MUTED));
        header.add(titles, BorderLayout.CENTER);

        lblWelcome.setFont(Theme.BODY_BOLD);
        lblWelcome.setForeground(Theme.ACCENT);
        header.add(lblWelcome, BorderLayout.EAST);
        return header;
    }

    private JScrollPane buildRoomTable() {
        roomTable.setFont(Theme.BODY_BOLD);
        roomTable.setRowHeight(40);
        roomTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        roomTable.setShowVerticalLines(false);
        roomTable.setGridColor(Theme.BORDER);
        roomTable.setFillsViewportHeight(true);
        roomTable.setBackground(Theme.SURFACE);
        roomTable.setForeground(Theme.TEXT);
        roomTable.setSelectionBackground(Theme.PRIMARY_DARK);
        roomTable.setSelectionForeground(java.awt.Color.WHITE);
        roomTable.getTableHeader().setReorderingAllowed(false);
        roomTable.getTableHeader().setPreferredSize(new Dimension(0, 34));
        roomTable.getTableHeader().setDefaultRenderer(new HeaderRenderer());
        roomTable.setDefaultRenderer(Object.class, new RoomCellRenderer());
        roomTable.getColumnModel().getColumn(0).setMaxWidth(60);
        roomTable.getColumnModel().getColumn(1).setPreferredWidth(220);
        roomTable.getColumnModel().getColumn(2).setPreferredWidth(150);

        // 방을 더블클릭해도 입장
        roomTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) joinSelectedRoom();
            }
        });

        JScrollPane scroll = Theme.scroll(roomTable);
        scroll.getViewport().setBackground(Theme.SURFACE);
        return scroll;
    }

    private JPanel buildButtons() {
        JButton btnMain = Theme.button("메인으로", Theme.NEUTRAL);
        JButton btnRefresh = Theme.button("새로고침", Theme.NEUTRAL);
        JButton btnCreate = Theme.button("방 만들기", Theme.PRIMARY);
        JButton btnJoin = Theme.button("입장", Theme.SUCCESS);
        for (JButton b : new JButton[]{btnMain, btnRefresh, btnCreate, btnJoin}) {
            b.setPreferredSize(new Dimension(120, 42));
        }

        btnMain.addActionListener(e -> backToMain());
        btnRefresh.addActionListener(e -> connection.send(Protocol.ROOM_LIST));
        btnCreate.addActionListener(e -> openCreateRoomDialog());
        btnJoin.addActionListener(e -> joinSelectedRoom());

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(btnRefresh);
        right.add(btnCreate);
        right.add(btnJoin);
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.add(btnMain, BorderLayout.WEST);
        buttons.add(right, BorderLayout.EAST);
        return buttons;
    }

    private void openCreateRoomDialog() {
        CreateRoomDialog dialog = new CreateRoomDialog(this, username);
        dialog.setVisible(true); // 창이 닫힐 때까지 여기서 기다림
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
            Theme.message(this, "알림", "들어갈 방을 선택하세요.", false);
            return;
        }
        connection.send(Protocol.JOIN_ROOM, String.valueOf(tableModel.getValueAt(row, 0)));
    }

    // 방 목록 처리
    private void updateRoomList(String body) {
        tableModel.setRowCount(0);
        boolean newRoom = false;

        for (String roomInfo : body.isEmpty() ? new String[0] : body.split(";")) {
            String[] f = roomInfo.split(",");
            if (f.length < 7) continue;
            if (knownRooms.add(f[0]) && roomListLoaded) newRoom = true;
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
        // 처음 받은 목록이 아니고 새 방이 생겼으면 알림음
        if (newRoom && isVisible()) Sound.newRoom();
        roomListLoaded = true;
    }

    // 방 입장 성공하면 게임 화면으로 바꿈
    private void openGameRoom(String body) {
        String[] f = body.split("\\|");
        GameClient game = new GameClient(connection, this, username,
                f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]));
        connection.setListener(game); // 이제부터 서버 메시지는 게임 화면이 받음
        Theme.placeLike(game, this);
        game.setVisible(true);
        setVisible(false);
    }

    // 메인 화면에서 들어올 때 최신 방 목록 요청
    public void enter() {
        setVisible(true);
        connection.send(Protocol.ROOM_LIST);
    }

    // 게임 방에서 나와서 로비로 돌아왔을 때
    public void returnToLobby(Window from) {
        connection.setListener(this);
        Theme.placeLike(this, from);
        enter();
    }

    private void backToMain() {
        setVisible(false);
        main.returnToMain(this);
    }

    public void exitApp() {
        main.exitApp();
    }

    @Override
    public void onMessage(String cmd, String body) {
        switch (cmd) {
            case Protocol.ROOM_LIST -> updateRoomList(body);
            case Protocol.ROOM_JOINED -> openGameRoom(body);
            case Protocol.ROOM_FAIL -> Theme.message(this, "알림", body, true);
            default -> { } // 로비에서는 다른 메시지를 안 씀
        }
    }

    @Override
    public void onDisconnected() {
        Theme.message(this, "연결 끊김", "서버와 연결이 끊어졌습니다.", true);
        exitApp();
    }

    // 표 머리글 (어두운 바탕에 노란 글씨)
    private static class HeaderRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focus, row, column);
            setFont(Theme.BODY_BOLD);
            setBackground(Theme.SURFACE_LIGHT);
            setForeground(Theme.TEXT);
            setHorizontalAlignment(column == 1 ? SwingConstants.LEFT : SwingConstants.CENTER);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 2, 0, Theme.PRIMARY),
                    BorderFactory.createEmptyBorder(0, 10, 0, 10)));
            return this;
        }
    }

    // 방 목록 칸 (줄마다 배경색을 번갈아 칠함)
    private static class RoomCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, false, row, column);
            setHorizontalAlignment(column == 1 ? SwingConstants.LEFT : SwingConstants.CENTER);
            setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            if (selected) {
                setBackground(Theme.PRIMARY_DARK);
                setForeground(java.awt.Color.WHITE);
                return this;
            }
            setBackground(row % 2 == 0 ? Theme.SURFACE : Theme.SURFACE_LIGHT);
            String text = String.valueOf(value);
            if (column == 5) {
                setForeground(text.equals("대기 중") ? Theme.SUCCESS : Theme.PRIMARY);
            } else if (column == 3) {
                setForeground(Theme.DANGER);
            } else {
                setForeground(Theme.TEXT);
            }
            return this;
        }
    }
}

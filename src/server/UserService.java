package server;

import common.Protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

public class UserService extends Thread {
    private static final int MAX_CHAT_LENGTH = 100; // 채팅 한 번에 보낼 수 있는 글자 수
    private static final int MAX_WORD_LENGTH = 30;  // 단어 최대 글자 수 (사전 단어보다 충분히 길게)

    private Socket socket; // 이 사용자와 연결된 소켓
    private GameServer server; // users 명단에 접근하기 위해 서버 참조
    private DataInputStream dis;
    private DataOutputStream dos;
    private volatile String username = "";
    private int hp = 3; // 기본 체력 3
    private volatile Room room;  // 지금 들어가 있는 방 (로비에 있으면 null)
    private volatile int character = 0;        // 고른 캐릭터 번호 (0 ~ 3)
    private boolean ready = false;             // 방에서 [준비]를 눌렀는지 (방장은 쓰지 않음)
    private String item = Protocol.ITEM_HEAL; // 게임 전에 고른 아이템
    private boolean itemUsed = false;          // 이번 판에 아이템을 썼는지
    private final Object writeLock = new Object(); // 여러 스레드가 동시에 보내도 메시지가 섞이지 않게 하는 락

    public UserService(Socket socket, GameServer server) {
        this.socket = socket;
        this.server = server;
        try {
            dis = new DataInputStream(socket.getInputStream());
            dos = new DataOutputStream(socket.getOutputStream());
        } catch (IOException e) {
            System.out.println("스트림 생성 오류: " + e.getMessage());
        }
    }

    // 지정한 사용자에게 메시지 보내기
    // 사용자 스레드, 타이머 스레드, 다른 사람의 스레드가 동시에 부를 수 있으므로 한 번에 하나씩만 쓴다
    public void writeOne(String msg) {
        synchronized (writeLock) {
            try {
                dos.writeUTF(msg); // 문자열은 writeUTF() 로 보낸다
            } catch (IOException e) {
                System.out.println("전송 오류: " + username);
            }
        }
    }

    // 사용자 닉네임 반환
    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public int getCharacter() {
        return character;
    }

    public boolean isReady() {
        return ready;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }

    // 체력 관련 메서드
    public int getHp() {
        return hp;
    }

    public void setHp(int hp) {
        this.hp = hp;
    }

    public void decreaseHp() {
        this.hp--;
    }

    public void increaseHp() {
        this.hp++;
    }

    public String getItem() {
        return item;
    }

    public void setItem(String item) {
        this.item = item;
    }

    public boolean isItemUsed() {
        return itemUsed;
    }

    public void setItemUsed(boolean itemUsed) {
        this.itemUsed = itemUsed;
    }

    public boolean isSurviving() {
        return this.hp > 0;
    }

    public Room getRoom() {
        return room;
    }

    public void setRoom(Room room) {
        this.room = room;
    }

    @Override
    public void run() {
        try {
            while (true) {
                String msg = dis.readUTF();                // 메시지 올 때까지 대기
                String[] parts = msg.split("\\|", 2);      // "CHAT|안녕" → ["CHAT", "안녕"] 으로 분리
                try {
                    handleMessage(parts[0], parts.length > 1 ? parts[1] : "");
                } catch (RuntimeException e) {
                    // 메시지 하나 처리 중 오류가 나도 스레드가 죽지 않게 한다.
                    // 스레드가 죽으면 이 사용자가 방에서 빠지지 않아 그 사람 차례에서 게임이 멈춘다
                    System.out.println("메시지 처리 오류 (" + username + "): " + msg + " / " + e);
                }
            }
        } catch (IOException e) {
            // 클라이언트가 창을 닫으면 readUTF에서 예외 발생 → 여기로 옴
            server.removeUser(this);
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    // 명령어별로 처리할 메서드를 고른다
    private void handleMessage(String cmd, String body) {
        if (username.isEmpty() && !cmd.equals(Protocol.JOIN)) return; // 닉네임 등록 전 명령은 무시

        switch (cmd) {
            case Protocol.JOIN -> handleJoin(body);
            case Protocol.ROOM_LIST -> writeOne(server.buildRoomList());
            case Protocol.RANKING -> writeOne(server.buildRanking(username));
            case Protocol.CHARACTER -> handleCharacter(body);
            case Protocol.CREATE_ROOM -> handleCreateRoom(body);
            case Protocol.JOIN_ROOM -> handleJoinRoom(body);
            case Protocol.LEAVE_ROOM -> server.leaveRoom(this);
            case Protocol.CHAT, Protocol.WORD, Protocol.START, Protocol.READY,
                 Protocol.ITEM_SELECT, Protocol.ITEM_USE -> handleRoomCommand(cmd, body);
            default -> System.out.println("알 수 없는 명령: " + cmd);
        }
    }

    // JOIN|닉네임|캐릭터번호. 접속 직후 닉네임 등록 → 로비에 들어오므로 방 목록을 보내 준다.
    // 구분자가 들어 있으면 서버가 고친 이름을 WELCOME으로 알려 주고, 이미 접속 중인 이름이면 거절한다.
    private void handleJoin(String body) {
        if (!username.isEmpty()) return; // 이미 등록됨
        String[] f = body.split("\\|");
        if (f.length > 1) character = parseCharacter(f[1]);
        if (server.registerName(this, f.length > 0 ? f[0] : "") == null) {
            writeOne(Protocol.make(Protocol.JOIN_FAIL, "이미 접속 중인 닉네임입니다. 다른 닉네임을 입력하세요."));
            return;
        }
        System.out.println(username + " 입장. 현재 접속자 수: " + server.getUserCount());
        writeOne(Protocol.make(Protocol.WELCOME, username));
        writeOne(server.buildRoomList());
    }

    // CHARACTER|번호. 방 안에서 바꾸면 방 사람들 화면에도 바로 바뀐다
    private void handleCharacter(String body) {
        character = parseCharacter(body);
        Room myRoom = room;
        if (myRoom != null) myRoom.characterChanged();
    }

    // 범위를 벗어나거나 숫자가 아니면 0번 캐릭터
    private static int parseCharacter(String text) {
        try {
            int n = Integer.parseInt(text.trim());
            return n >= 0 && n < Protocol.CHARACTER_COUNT ? n : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // CREATE_ROOM|제목|제한시간|체력|최대인원
    private void handleCreateRoom(String body) {
        if (room != null) {
            writeOne(Protocol.make(Protocol.ROOM_FAIL, "이미 방에 들어가 있습니다."));
            return;
        }
        String[] f = body.split("\\|");
        try {
            // 방 목록 형식에 쓰는 구분자(, ; |)는 제목에서 지운다
            String title = f[0].replaceAll("[,;|]", "").trim();
            int timeLimit = Integer.parseInt(f[1]);
            int hp = Integer.parseInt(f[2]);
            int maxPlayers = Integer.parseInt(f[3]);

            if (title.isEmpty()) title = username + "님의 방";
            if (title.length() > 20) title = title.substring(0, 20);
            if (timeLimit < 1 || hp < 1 || maxPlayers < 2 || maxPlayers > 4) {
                writeOne(Protocol.make(Protocol.ROOM_FAIL, "방 설정 값이 올바르지 않습니다."));
                return;
            }
            server.createRoom(this, title, timeLimit, hp, maxPlayers);
        } catch (ArrayIndexOutOfBoundsException | NumberFormatException e) {
            writeOne(Protocol.make(Protocol.ROOM_FAIL, "방 만들기 형식이 올바르지 않습니다."));
        }
    }

    // JOIN_ROOM|방번호
    private void handleJoinRoom(String body) {
        if (room != null) {
            writeOne(Protocol.make(Protocol.ROOM_FAIL, "이미 방에 들어가 있습니다."));
            return;
        }
        try {
            server.joinRoom(this, Integer.parseInt(body.trim()));
        } catch (NumberFormatException e) {
            writeOne(Protocol.make(Protocol.ROOM_FAIL, "방 번호가 올바르지 않습니다."));
        }
    }

    // 채팅, 단어, 게임 시작, 아이템은 방 안에서만 쓸 수 있다
    private void handleRoomCommand(String cmd, String body) {
        Room myRoom = room;
        if (myRoom == null) {
            writeOne(Protocol.make(Protocol.CHAT, "[알림] 먼저 방에 들어가야 합니다."));
            return;
        }
        switch (cmd) {
            case Protocol.CHAT -> myRoom.broadcast(Protocol.make(Protocol.CHAT, username + ": " + limit(body, MAX_CHAT_LENGTH)));
            case Protocol.WORD -> myRoom.processWord(this, limit(body, MAX_WORD_LENGTH));
            case Protocol.START -> myRoom.startGame(this);
            case Protocol.READY -> myRoom.toggleReady(this);
            case Protocol.ITEM_SELECT -> myRoom.selectItem(this, body.trim());
            case Protocol.ITEM_USE -> myRoom.useItem(this);
        }
    }

    // 너무 긴 글은 자른다. writeUTF는 한 번에 64KB까지만 보낼 수 있어, 아주 긴 글은 다른 사람에게 전달되지 않는다
    private static String limit(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }
}

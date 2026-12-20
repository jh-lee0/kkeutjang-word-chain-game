package server;

import common.Protocol;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Collections;
import java.util.Vector;

// 서버 (접속을 받아 사용자마다 UserService 스레드를 만들고 방 목록 관리)
public class GameServer {
    private final Vector<UserService> users = new Vector<>(); // 접속한 모든 사용자
    private final Vector<Room> rooms = new Vector<>();        // 방 목록
    private final WordDictionary dictionary = new WordDictionary(); // 단어 사전 (모든 방이 같이 씀)
    private final RankingStore ranking = new RankingStore("ranking.txt"); // 승패 기록
    private int nextRoomId = 1;                                // 다음 방 번호

    // 사전 파일 경로 (실행 인자로 변경 가능)
    public void start(String dictionaryPath) {
        // 사전이 비어 있으면 모든 단어가 오답이라 서버를 안 켬
        if (!dictionary.loadDictionary(dictionaryPath) || dictionary.getWordCount() == 0) {
            System.out.println("단어 사전을 읽지 못해 서버를 종료합니다. 경로: "
                    + new java.io.File(dictionaryPath).getAbsolutePath());
            System.out.println("프로젝트 폴더에서 실행하거나, 사전 파일 경로를 실행 인자로 주세요.");
            return;
        }

        ranking.load();

        try (ServerSocket serverSocket = new ServerSocket(Protocol.PORT)) {
            System.out.println("서버 시작. 포트: " + Protocol.PORT);
            printAddresses();

            while (true) {
                Socket socket = serverSocket.accept();
                UserService userService = new UserService(socket, this);
                users.add(userService);
                userService.start();
                System.out.println("현재 접속자 수: " + users.size());
            }
        } catch (IOException e) {
            System.out.println("서버 오류: " + e.getMessage());
        }
    }

    // 다른 컴퓨터에서 접속할 때 넣을 IP 주소 출력
    private void printAddresses() {
        System.out.println("이 컴퓨터에서 접속: 127.0.0.1");
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                // 가상 머신용 네트워크는 다른 컴퓨터가 못 쓰니까 뺌
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual() || ni.getDisplayName().contains("Virtual")) continue;
                for (InetAddress addr : Collections.list(ni.getInetAddresses())) {
                    if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
                        System.out.println("다른 컴퓨터에서 접속: " + addr.getHostAddress() + "  (" + ni.getDisplayName() + ")");
                    }
                }
            }
        } catch (SocketException e) {
            System.out.println("네트워크 주소를 확인하지 못했습니다: " + e.getMessage());
        }
    }

    // 닉네임 등록 (이미 접속 중인 이름이면 null)
    // 같은 이름 두 명이 동시에 들어오지 못하게 확인이랑 등록을 한 번에 처리
    public synchronized String registerName(UserService user, String requested) {
        // | , ; 는 메시지 구분자라서 지우고, [입장] 같은 알림을 흉내 못 내게 대괄호도 지움
        String base = requested.replaceAll("[|,;\\[\\]]", "").trim();
        if (base.isEmpty()) base = "손님";
        if (base.length() > 10) base = base.substring(0, 10);

        if (isNameTaken(base)) return null;
        user.setUsername(base);
        return base;
    }

    private boolean isNameTaken(String name) {
        for (UserService u : users.toArray(new UserService[0])) {
            if (name.equals(u.getUsername())) return true;
        }
        return false;
    }

    // 방을 만들고 만든 사람을 바로 입장시킴 (만든 사람이 방장)
    public synchronized void createRoom(UserService owner, String title, int turnTimeLimit, int startHp, int maxPlayers) {
        Room room = new Room(nextRoomId++, title, turnTimeLimit, startHp, maxPlayers, dictionary, ranking,
                this::broadcastRoomList);
        rooms.add(room);
        enterRoom(owner, room);
    }

    // 방 번호로 입장
    public synchronized void joinRoom(UserService user, int roomId) {
        Room room = findRoom(roomId);
        if (room == null) {
            user.writeOne(Protocol.make(Protocol.ROOM_FAIL, "존재하지 않는 방입니다."));
            return;
        }
        enterRoom(user, room);
    }

    private void enterRoom(UserService user, Room room) {
        if (!room.tryAddUser(user)) {
            user.writeOne(Protocol.make(Protocol.ROOM_FAIL, "방이 가득 찼거나 게임이 진행 중입니다."));
            return;
        }
        broadcastRoomList();
    }

    // 방 나가기 (방이 비면 방 삭제)
    public synchronized void leaveRoom(UserService user) {
        Room room = user.getRoom();
        if (room == null) return;

        room.removeUser(user);
        if (room.isEmpty()) {
            rooms.remove(room);
        }
        user.writeOne(Protocol.ROOM_LEFT);
        broadcastRoomList();
    }

    // 접속이 끊긴 사용자를 방과 서버 명단에서 지움
    public synchronized void removeUser(UserService user) {
        leaveRoom(user);
        users.remove(user);
        if (!user.getUsername().isEmpty()) { // 닉네임 등록 전에 끊긴 사람은 알리지 않음
            System.out.println(user.getUsername() + " 퇴장. 현재 접속자 수: " + users.size());
        }
    }

    // 방 목록 문자열 만들기 (방마다 ; 로 구분)
    public String buildRoomList() {
        StringBuilder sb = new StringBuilder(Protocol.ROOM_LIST + Protocol.SEP);
        Room[] snapshot = rooms.toArray(new Room[0]);
        for (int i = 0; i < snapshot.length; i++) {
            Room r = snapshot[i];
            if (i > 0) sb.append(';');
            sb.append(r.getId()).append(',')
              .append(r.getTitle()).append(',')
              .append(r.getTurnTimeLimit()).append(',')
              .append(r.getStartHp()).append(',')
              .append(r.getUserCount()).append(',')
              .append(r.getMaxPlayers()).append(',')
              .append(r.isGameStarted());
        }
        return sb.toString();
    }

    // 로비에 있는 사람들에게 최신 방 목록 전송
    // Room이 락을 잡은 채로 부를 수 있어서 여기서는 락 없이 목록 복사본만 씀
    public void broadcastRoomList() {
        String list = buildRoomList();
        for (UserService u : users.toArray(new UserService[0])) {
            if (u.getRoom() == null) {
                u.writeOne(list);
            }
        }
    }

    private Room findRoom(int roomId) {
        for (Room r : rooms.toArray(new Room[0])) {
            if (r.getId() == roomId) return r;
        }
        return null;
    }

    // 랭킹 응답
    public String buildRanking(String me) {
        return Protocol.make(Protocol.RANKING, ranking.buildRanking(me));
    }

    public int getUserCount() {
        return users.size();
    }

    public static void main(String[] args) {
        // 실행 인자가 없으면 기본 사전 사용
        String dictionaryPath = args.length > 0 ? args[0] : "data/words.txt";
        new GameServer().start(dictionaryPath);
    }
}

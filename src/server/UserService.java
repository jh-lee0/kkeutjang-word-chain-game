package server;

import common.Protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

public class UserService extends Thread {
    private Socket socket; // 이 사용자와 연결된 소켓
    private GameServer server; // users 명단에 접근하기 위해 서버 참조
    private DataInputStream dis;
    private DataOutputStream dos;
    private String username = "";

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
    public void writeOne(String msg) {
        try {
            dos.writeUTF(msg); // 문자열은 writeUTF() 로 보낸다
        } catch (IOException e) {
            System.out.println("전송 오류: " + username);
        }
    }

    // 접속한 사용자 모두에게 메시지 보내기
    public void writeAll(String msg) {
        for (UserService user : server.getUsers()) {
            user.writeOne(msg);
        }
    }

    // 사용자 닉네임 반환
    public String getUsername() {
        return username;
    }



    @Override
    public void run() {
        try {
            while (true) {
                String msg = dis.readUTF();                // 메시지 올 때까지 대기
                String[] parts = msg.split("\\|", 2);      // "CHAT|안녕" → ["CHAT", "안녕"] 으로 분리
                String cmd = parts[0];
                String body = parts.length > 1 ? parts[1] : "";

                if (cmd.equals(Protocol.JOIN)) {
                    username = body;
                    System.out.println(username + " 입장. 현재 접속자 수: " + server.getUsers().size());
                    writeOne(Protocol.WELCOME + Protocol.SEP + username + "님 환영합니다.");
                } else if (cmd.equals(Protocol.CHAT)) {
                    writeAll(Protocol.CHAT + Protocol.SEP + username + ": " + body);
                } else if (cmd.equals(Protocol.WORD)) {
                    // 단어 판정 요청 전달
                    server.processWord(this, body);
                } else if (cmd.equals(Protocol.START)) {
                    // 게임 시작 요청 전달
                    server.startGame();
                }
            }
        } catch (IOException e) {
            // 클라이언트가 창을 닫으면 readUTF에서 예외 발생 → 여기로 옴
            System.out.println(username + " 퇴장");
            server.getUsers().remove(this);
            try { socket.close(); } catch (IOException ignored) {}
        }
    }
}

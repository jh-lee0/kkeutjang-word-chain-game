package client;

import common.Protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

import javax.swing.SwingUtilities;

/**
 * 서버와의 소켓 연결 하나. 로비와 게임 화면이 이 연결을 같이 쓴다.
 *
 * 수신 스레드가 서버 메시지를 받아, 지금 화면(listener)에게 넘긴다.
 * Swing 화면은 이벤트 디스패치 스레드(EDT)에서만 바꿔야 하므로 SwingUtilities.invokeLater로 넘긴다.
 */
public class ServerConnection {

    // 서버 메시지를 받는 화면이 구현하는 인터페이스
    public interface MessageListener {
        void onMessage(String cmd, String body);
        void onDisconnected();
    }

    private final Socket socket;
    private final DataInputStream dis;
    private final DataOutputStream dos;
    private volatile MessageListener listener;
    private volatile boolean closing = false;

    // 접속을 기다리는 최대 시간. 없는 IP를 넣어도 로그인 창이 오래 멈추지 않게 한다
    private static final int CONNECT_TIMEOUT_MS = 3000;

    public ServerConnection(String ip, int port) throws IOException {
        socket = new Socket();
        socket.connect(new InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS);
        dis = new DataInputStream(socket.getInputStream());
        dos = new DataOutputStream(socket.getOutputStream());
    }

    // 화면이 바뀔 때마다 메시지를 받을 화면을 바꿔 끼운다
    public void setListener(MessageListener listener) {
        this.listener = listener;
    }

    // 닉네임과 캐릭터를 보내고 수신 스레드를 시작한다 (첫 화면의 listener를 정한 뒤에 부른다)
    public void start(String username, int character) {
        send(Protocol.JOIN, username, String.valueOf(character));
        Thread reader = new Thread(this::receiveLoop);
        reader.setDaemon(true);
        reader.start();
    }

    private void receiveLoop() {
        try {
            while (true) {
                String msg = dis.readUTF();
                String[] parts = msg.split("\\|", 2);
                String cmd = parts[0];
                String body = parts.length > 1 ? parts[1] : "";
                // 메시지를 꺼내는 시점의 화면에 전달 (ROOM_JOINED 직후 화면이 바뀌어도 순서대로 맞는 화면에 감)
                SwingUtilities.invokeLater(() -> {
                    MessageListener l = listener;
                    if (l != null) l.onMessage(cmd, body);
                });
            }
        } catch (IOException e) {
            if (!closing) {
                SwingUtilities.invokeLater(() -> {
                    MessageListener l = listener;
                    if (l != null) l.onDisconnected();
                });
            }
        }
    }

    // 명령과 값들을 | 로 이어 보낸다. 예: send("CREATE_ROOM", "방제목", "15", "3", "4")
    public synchronized void send(String cmd, String... fields) {
        try {
            dos.writeUTF(Protocol.make(cmd, (Object[]) fields));
        } catch (IOException e) {
            System.out.println("전송 실패: " + e.getMessage());
        }
    }

    public void close() {
        closing = true;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}

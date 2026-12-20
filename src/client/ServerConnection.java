package client;

import common.Protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

import javax.swing.SwingUtilities;

// 서버와 연결된 소켓 하나 (로비와 게임 화면이 같이 씀)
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

    // 접속을 기다리는 최대 시간 (없는 IP를 넣어도 오래 안 멈추게)
    private static final int CONNECT_TIMEOUT_MS = 3000;

    public ServerConnection(String ip, int port) throws IOException {
        socket = new Socket();
        socket.connect(new InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS);
        dis = new DataInputStream(socket.getInputStream());
        dos = new DataOutputStream(socket.getOutputStream());
    }

    // 화면이 바뀔 때마다 메시지 받을 화면도 바꿔 끼움
    public void setListener(MessageListener listener) {
        this.listener = listener;
    }

    // 닉네임을 보내고 메시지 받는 스레드 시작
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
                // Swing 화면은 화면 스레드(EDT)에서만 바꿔야 해서 invokeLater로 넘김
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

    // 명령과 값들을 | 로 이어서 보냄 (예: send("CREATE_ROOM", "방제목", "15", "3", "4"))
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

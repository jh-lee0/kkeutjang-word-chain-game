package client;

import common.Protocol;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

public class GameClient extends JFrame {
    private JPanel contentPane;
    private JTextField txtInput;
    private JButton btnSend;
    private JTextArea textArea;
    private JLabel lblUserName;

    private String username;
    private Socket socket;
    private DataInputStream dis;
    private DataOutputStream dos;

    public GameClient(String username, String ipAddr, String portNo) {
        this.username = username;

        setTitle("끝장 - " + username);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setBounds(100, 100, 392, 462);
        contentPane = new JPanel();
        contentPane.setBorder(new EmptyBorder(5, 5, 5, 5));
        setContentPane(contentPane);
        contentPane.setLayout(null);

        JScrollPane scrollPane = new JScrollPane();
        scrollPane.setBounds(12, 10, 352, 340);
        contentPane.add(scrollPane);

        textArea = new JTextArea();
        textArea.setEditable(false);
        scrollPane.setViewportView(textArea);

        lblUserName = new JLabel(username + ">");
        lblUserName.setHorizontalAlignment(SwingConstants.CENTER);
        lblUserName.setBounds(12, 364, 67, 40);
        contentPane.add(lblUserName);

        txtInput = new JTextField();
        txtInput.setBounds(91, 365, 185, 40);
        contentPane.add(txtInput);

        btnSend = new JButton("Send");
        btnSend.setBounds(288, 364, 76, 40);
        contentPane.add(btnSend);

        setVisible(true);
        appendText("서버 접속 중... " + ipAddr + ":" + portNo);

        try {
            socket = new Socket(ipAddr, Integer.parseInt(portNo));
            dis = new DataInputStream(socket.getInputStream());
            dos = new DataOutputStream(socket.getOutputStream());

            sendMessage(Protocol.JOIN + Protocol.SEP + username);

            new ListenNetwork().start();

            SendAction action = new SendAction();
            btnSend.addActionListener(action);
            txtInput.addActionListener(action);
            txtInput.requestFocus();
        } catch (NumberFormatException | IOException e) {
            appendText("접속 실패: " + e.getMessage());
        }
    }

    class ListenNetwork extends Thread {
        @Override
        public void run() {
            try {
                while (true) {
                    String msg = dis.readUTF();
                    String[] parts = msg.split("\\|", 2);
                    String cmd = parts[0];
                    String body = parts.length > 1 ? parts[1] : "";

                    if (cmd.equals(Protocol.WELCOME)) {
                        appendText("[알림] " + body);
                    } else if (cmd.equals(Protocol.CHAT)) {
                        appendText(body);
                    } else if (cmd.equals(Protocol.RESULT)) {
                        // 단어 판정 결과 처리 (OK / FAIL)
                        String[] res = body.split("\\|", 2);
                        if (res[0].equals("OK")) {
                            appendText("[정답] " + res[1]);
                        } else {
                            appendText("[실패] " + res[1]);
                        }
                    } else if (cmd.equals(Protocol.TURN)) {
                        // 턴 안내
                        if (body.equals(username)) {
                            appendText(">>> 나의 턴입니다! 단어를 입력하세요. <<<");
                        } else {
                            appendText(">>> " + body + "님의 턴입니다. <<<");
                        }
                    } else {
                        appendText(msg);
                    }
                }
            } catch (IOException e) {
                appendText("서버와 연결이 끊어졌습니다.");
                try { socket.close(); } catch (IOException ignored) {}
            }
        }
    }

    class SendAction implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {
            String text = txtInput.getText().trim();
            if (text.isEmpty()) return;

            if (text.equals("/start")) {
                // 게임 시작 명령어 전송
                sendMessage(Protocol.START);
            } else if (text.startsWith("/c ")) {
                // 일반 채팅 전송 (/c 할말)
                sendMessage(Protocol.CHAT + Protocol.SEP + text.substring(3));
            } else {
                // 기본 입력은 끝말잇기 단어 전송
                sendMessage(Protocol.WORD + Protocol.SEP + text);
            }

            txtInput.setText("");
            txtInput.requestFocus();
        }
    }

    public void appendText(String msg) {
        textArea.append(msg + "\n");
        textArea.setCaretPosition(textArea.getText().length());
    }

    public void sendMessage(String msg) {
        try {
            dos.writeUTF(msg);
        } catch (IOException e) {
            appendText("전송 실패: " + e.getMessage());
        }
    }
}

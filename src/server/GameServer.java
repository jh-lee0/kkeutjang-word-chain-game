package server;

import common.Protocol;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashSet;
import java.util.Vector;

public class GameServer {
    // 접속한 사용자 명단
    private Vector<UserService> users = new Vector<>();

    // 끝말잇기 게임 상태 관리 필드
    private WordDictionary dictionary = new WordDictionary(); // 단어 사전 객체
    private String currentWord = "";                          // 현재 제시어
    private HashSet<String> usedWords = new HashSet<>();      // 이미 사용된 단어 목록
    private int currentTurnIndex = 0;                         // 현재 턴인 사용자의 번호
    private boolean isGameStarted = false;                    // 게임 진행 중 여부

    public void start() {
        // 단어 사전 로드
        dictionary.loadDictionary("data/words.txt");

        try {
            // 서버 소켓 생성
            ServerSocket serverSocket = new ServerSocket(Protocol.PORT);
            System.out.println("서버 시작. 포트: " + Protocol.PORT);

            while (true) {
                // 플레이어 기다리다가 소켓 생성해 반환
                Socket socket = serverSocket.accept();
                // UserService 생성해 users 목록에 담기
                UserService userService = new UserService(socket, this);
                users.add(userService);
                userService.start();
                System.out.println("현재 접속자 수: " + users.size());
            }
        } catch (IOException e) {
            System.out.println("서버 오류: " + e.getMessage());
        }
    }

    // 접속한 모든 사용자에게 메시지 전송 (브로드캐스트)
    public void broadcast(String msg) {
        for (UserService user : users) {
            user.writeOne(msg);
        }
    }

    // 게임 시작 처리
    public synchronized void startGame() {
        if (users.isEmpty()) return;

        isGameStarted = true;
        currentWord = "";
        usedWords.clear();
        currentTurnIndex = 0;

        UserService firstUser = users.get(currentTurnIndex);
        broadcast(Protocol.CHAT + Protocol.SEP + "=== 끝말잇기 게임이 시작되었습니다! ===");
        broadcast(Protocol.TURN + Protocol.SEP + firstUser.getUsername());
        broadcast(Protocol.CHAT + Protocol.SEP + "[턴 안내] " + firstUser.getUsername() + "님의 차례입니다. 첫 단어를 입력하세요!");
    }

    // [핵심] 단어 3단계 판정 및 턴 넘기기 로직
    public synchronized void processWord(UserService sender, String word) {
        // 0. 게임 진행 여부 확인
        if (!isGameStarted) {
            sender.writeOne(Protocol.CHAT + Protocol.SEP + "[알림] 게임이 아직 시작되지 않았습니다. (/start 로 시작)");
            return;
        }

        // 1. 자기 턴인지 확인
        UserService currentTurnUser = users.get(currentTurnIndex);
        if (sender != currentTurnUser) {
            sender.writeOne(Protocol.CHAT + Protocol.SEP + "[경고] 지금은 " + currentTurnUser.getUsername() + "님의 차례입니다!");
            return;
        }

        word = word.trim();

        // 2. 단어 길이 확인 (2글자 이상)
        if (word.length() < 2) {
            sender.writeOne(Protocol.RESULT + Protocol.SEP + "FAIL|단어는 2글자 이상이어야 합니다.");
            return;
        }

        // 3. 앞 단어 끝 글자와 일치하는지 확인 (첫 단어가 아닐 때)
        if (!currentWord.isEmpty()) {
            char lastChar = currentWord.charAt(currentWord.length() - 1);
            char firstChar = word.charAt(0);
            if (lastChar != firstChar) {
                sender.writeOne(Protocol.RESULT + Protocol.SEP + "FAIL|'" + lastChar + "'(으)로 시작하는 단어여야 합니다.");
                return;
            }
        }

        // 4. 이미 사용한 단어인지 중복 확인
        if (usedWords.contains(word)) {
            sender.writeOne(Protocol.RESULT + Protocol.SEP + "FAIL|이미 사용된 단어입니다: " + word);
            return;
        }

        // 5. 사전에 있는 단어인지 검사
        if (!dictionary.contains(word)) {
            sender.writeOne(Protocol.RESULT + Protocol.SEP + "FAIL|사전에 없는 단어입니다: " + word);
            return;
        }

        // === 모든 판정 통과 (성공) ===
        usedWords.add(word);
        currentWord = word;

        // 다음 사람에게 턴 넘기기
        currentTurnIndex = (currentTurnIndex + 1) % users.size();
        UserService nextUser = users.get(currentTurnIndex);

        // 결과 및 다음 턴 브로드캐스트
        broadcast(Protocol.RESULT + Protocol.SEP + "OK|" + sender.getUsername() + ": " + word);
        broadcast(Protocol.TURN + Protocol.SEP + nextUser.getUsername());
        broadcast(Protocol.CHAT + Protocol.SEP + "[턴 안내] 다음 차례는 " + nextUser.getUsername() + "님입니다. ('" + word.charAt(word.length() - 1) + "'(으)로 시작)");
    }

    public Vector<UserService> getUsers() {
        return users;
    }

    public static void main(String[] args) {
        new GameServer().start();
    }
}

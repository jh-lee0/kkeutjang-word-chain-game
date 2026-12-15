package server;

import common.Protocol;
import common.WordRule;

import java.util.HashSet;
import java.util.Vector;

/**
 * 게임 방 하나. 방마다 참가자와 끝말잇기 진행 상태(제시어, 턴, 타이머)를 따로 가진다.
 *
 * 스레드: 참가자마다 UserService 스레드가 있고, 방마다 타이머 스레드가 하나 있다.
 * 이들이 같은 게임 상태를 바꾸므로, 상태를 바꾸는 메서드는 synchronized로 한 번에 하나씩만 실행한다.
 */
public class Room {
    // 방 정보 (방을 만들 때 정해짐)
    private final int id;
    private final String title;
    private final int turnTimeLimit;   // 턴당 제한시간(초): 난이도에 따라 15 / 10 / 5
    private final int startHp;         // 시작 체력
    private final int maxPlayers;      // 최대 인원 (2~4)

    private final WordDictionary dictionary;  // 모든 방이 서버의 사전 하나를 같이 쓴다
    private final Runnable onStatusChanged;   // 인원/게임 상태가 바뀌면 서버에 알려 로비 방 목록을 갱신
    private final Vector<UserService> users = new Vector<>(); // 이 방에 들어온 사람들 (0번이 방장)

    // 끝말잇기 게임 상태
    private String currentWord = "";
    private final HashSet<String> usedWords = new HashSet<>();
    private int currentTurnIndex = 0;
    private volatile boolean isGameStarted = false;

    // 제한시간 타이머
    private Thread timerThread;
    private volatile boolean timerRunning = false;
    private int remainingTime;   // 지금 턴의 남은 초 (심지 자르기 아이템이 절반으로 줄인다)

    public Room(int id, String title, int turnTimeLimit, int startHp, int maxPlayers,
                WordDictionary dictionary, Runnable onStatusChanged) {
        this.id = id;
        this.title = title;
        this.turnTimeLimit = turnTimeLimit;
        this.startHp = startHp;
        this.maxPlayers = maxPlayers;
        this.dictionary = dictionary;
        this.onStatusChanged = onStatusChanged;
    }

    // ===== 입장 / 퇴장 =====

    // 게임 중이 아니고 자리가 남아 있으면 입장시키고 true.
    // 확인과 입장을 한 락 안에서 해야, 그 사이에 게임이 시작되거나 자리가 차는 일을 막을 수 있다.
    // ROOM_JOINED를 방 메시지보다 먼저 보내야 클라이언트가 게임 화면으로 바뀐 뒤 입장 알림과 명단을 받는다.
    public synchronized boolean tryAddUser(UserService user) {
        if (isGameStarted || users.size() >= maxPlayers) return false;

        user.writeOne(Protocol.ROOM_JOINED + Protocol.SEP + id + Protocol.SEP + title + Protocol.SEP
                + turnTimeLimit + Protocol.SEP + startHp + Protocol.SEP + maxPlayers);
        users.add(user);
        user.setRoom(this);
        user.setHp(startHp);
        user.writeOne(Protocol.ITEM_SET + Protocol.SEP + user.getItem()); // 새 방에서도 고른 아이템 유지
        broadcast(Protocol.CHAT + Protocol.SEP + "[입장] " + user.getUsername() + "님이 들어왔습니다. ("
                + users.size() + "/" + maxPlayers + ")");
        broadcastPlayers();
        return true;
    }

    public synchronized void removeUser(UserService user) {
        int leftIndex = users.indexOf(user);
        if (leftIndex < 0) return;

        users.remove(leftIndex);
        user.setRoom(null);
        broadcast(Protocol.CHAT + Protocol.SEP + "[퇴장] " + user.getUsername() + "님이 나갔습니다.");
        broadcastPlayers();

        if (isGameStarted) {
            handleLeaveDuringGame(leftIndex);
        }
    }

    // 게임 중에 누가 나가면 턴 번호를 맞추고, 혼자 남았으면 게임을 끝낸다
    private void handleLeaveDuringGame(int leftIndex) {
        if (checkWinner()) return;

        if (leftIndex < currentTurnIndex) {
            currentTurnIndex--;          // 앞사람이 빠져 명단이 한 칸씩 당겨짐
        } else if (leftIndex == currentTurnIndex) {
            currentTurnIndex--;          // 턴 주인이 나감 → nextTurn이 +1 하므로 한 칸 앞으로 둔다
            nextTurn();
        }
    }

    public synchronized boolean isEmpty() {
        return users.isEmpty();
    }

    // 이 방 사람들에게만 메시지 전송.
    // 타이머 스레드도 부르므로, 다른 스레드가 명단을 바꿔도 문제없게 명단을 복사해서 보낸다.
    public void broadcast(String msg) {
        for (UserService user : users.toArray(new UserService[0])) {
            user.writeOne(msg);
        }
    }

    // 방 참가자 명단을 방 사람들에게 보낸다 (PLAYERS|이름1,이름2,...  맨 앞이 방장)
    private void broadcastPlayers() {
        StringBuilder sb = new StringBuilder();
        for (UserService u : users) {
            if (sb.length() > 0) sb.append(',');
            sb.append(u.getUsername());
        }
        broadcast(Protocol.PLAYERS + Protocol.SEP + sb);
    }

    // ===== 게임 진행 =====

    public synchronized void startGame(UserService requester) {
        if (isGameStarted) return;
        if (users.isEmpty() || users.get(0) != requester) {
            requester.writeOne(Protocol.CHAT + Protocol.SEP + "[알림] 방장만 게임을 시작할 수 있습니다.");
            return;
        }
        if (users.size() < 2) {
            requester.writeOne(Protocol.CHAT + Protocol.SEP + "[알림] 2명 이상 모여야 시작할 수 있습니다.");
            return;
        }

        isGameStarted = true;
        currentWord = "";
        usedWords.clear();
        currentTurnIndex = 0;

        // 모든 플레이어 체력과 아이템을 초기화하고 공지
        for (UserService user : users) {
            user.setHp(startHp);
            user.setItemUsed(false);
            broadcast(Protocol.HP + Protocol.SEP + user.getUsername() + Protocol.SEP + user.getHp());
        }

        UserService firstUser = users.get(currentTurnIndex);
        broadcast(Protocol.CHAT + Protocol.SEP + "=== 끝말잇기 게임이 시작되었습니다! ===");
        broadcast(Protocol.TURN + Protocol.SEP + firstUser.getUsername());
        broadcast(Protocol.CHAT + Protocol.SEP + "[턴 안내] " + firstUser.getUsername() + "님의 차례입니다. 첫 단어를 입력하세요!");

        startTurnTimer();
        onStatusChanged.run();
    }

    // 단어 판정: 오답이면 경고만 주고, 타이머가 끝났을 때만 체력을 깎는다
    public synchronized void processWord(UserService sender, String word) {
        if (!isGameStarted) {
            sender.writeOne(Protocol.CHAT + Protocol.SEP + "[알림] 게임이 아직 시작되지 않았습니다.");
            return;
        }

        UserService currentTurnUser = users.get(currentTurnIndex);
        if (sender != currentTurnUser) {
            sender.writeOne(Protocol.CHAT + Protocol.SEP + "[경고] 지금은 " + currentTurnUser.getUsername() + "님의 차례입니다!");
            return;
        }

        word = word.trim();
        String failReason = validateWord(word);
        if (failReason != null) {
            sender.writeOne(Protocol.RESULT + Protocol.SEP + "FAIL" + Protocol.SEP + failReason);
            return;
        }

        usedWords.add(word);
        currentWord = word;
        broadcast(Protocol.RESULT + Protocol.SEP + "OK" + Protocol.SEP + sender.getUsername() + Protocol.SEP + word);

        nextTurn();
    }

    // 끝말잇기 규칙 검사. 통과하면 null, 아니면 실패 이유를 돌려준다
    private String validateWord(String word) {
        if (word.length() < 2) {
            return "단어는 2글자 이상이어야 합니다.";
        }
        if (!currentWord.isEmpty()) {
            char lastChar = currentWord.charAt(currentWord.length() - 1);
            if (!WordRule.canFollow(lastChar, word.charAt(0))) {   // 두음법칙: 량 → 양도 허용
                return "'" + WordRule.startLetters(lastChar) + "'(으)로 시작하는 단어여야 합니다.";
            }
        }
        if (usedWords.contains(word)) {
            return "이미 사용된 단어입니다: " + word;
        }
        if (!dictionary.contains(word)) {
            return "사전에 없는 단어입니다: " + word;
        }
        return null;
    }

    // 다음 살아있는 플레이어에게 턴을 넘긴다
    private void nextTurn() {
        stopTimer();

        if (checkWinner()) return;

        int count = 0;
        do {
            currentTurnIndex = (currentTurnIndex + 1) % users.size();
            count++;
        } while (!users.get(currentTurnIndex).isSurviving() && count <= users.size());

        UserService nextUser = users.get(currentTurnIndex);
        broadcast(Protocol.TURN + Protocol.SEP + nextUser.getUsername());

        if (currentWord.isEmpty()) {
            broadcast(Protocol.CHAT + Protocol.SEP + "[턴 안내] 다음 차례는 " + nextUser.getUsername() + "님입니다. 첫 단어를 입력하세요!");
        } else {
            char nextChar = currentWord.charAt(currentWord.length() - 1);
            broadcast(Protocol.CHAT + Protocol.SEP + "[턴 안내] 다음 차례는 " + nextUser.getUsername() + "님입니다. ('" + WordRule.startLetters(nextChar) + "'(으)로 시작)");
        }

        startTurnTimer();
    }

    // 1초마다 남은 시간을 방 사람들에게 보내고, 0초가 되면 타임오버 처리
    private void startTurnTimer() {
        stopTimer();
        timerRunning = true;

        remainingTime = turnTimeLimit;
        timerThread = new Thread(() -> {
            while (timerRunning) {
                broadcast(Protocol.TIME + Protocol.SEP + getRemainingTime());
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return; // 단어 성공이나 턴 변경으로 타이머가 중단됨
                }
                if (tickTimer() <= 0) break;
            }

            if (timerRunning) {
                handleTimeOver();
            }
        });
        timerThread.setDaemon(true); // 서버가 꺼질 때 타이머 때문에 프로세스가 남지 않게 한다
        timerThread.start();
    }

    // 남은 시간은 타이머 스레드와 아이템을 쓰는 사용자 스레드가 같이 바꾸므로 락 안에서 읽고 쓴다
    private synchronized int getRemainingTime() {
        return remainingTime;
    }

    // 1초 줄이고 남은 시간을 돌려준다. 이미 교체된 옛 타이머면 새 턴의 시간을 건드리지 않는다
    private synchronized int tickTimer() {
        if (Thread.currentThread() != timerThread) return 0;
        return --remainingTime;
    }

    private void stopTimer() {
        timerRunning = false;
        if (timerThread != null) {
            timerThread.interrupt();
            timerThread = null;
        }
    }

    private synchronized void handleTimeOver() {
        // 락을 기다리는 사이 정답이 나와 타이머가 교체됐다면, 이 옛 타이머는 무시한다
        if (Thread.currentThread() != timerThread) return;
        if (!isGameStarted || users.isEmpty()) return;

        UserService currentTurnUser = users.get(currentTurnIndex);
        broadcast(Protocol.CHAT + Protocol.SEP + "[시간 초과] " + currentTurnUser.getUsername() + "님이 시간 내에 단어를 입력하지 못했습니다!");

        currentTurnUser.decreaseHp();
        broadcast(Protocol.HP + Protocol.SEP + currentTurnUser.getUsername() + Protocol.SEP + currentTurnUser.getHp());

        if (!currentTurnUser.isSurviving()) {
            broadcast(Protocol.CHAT + Protocol.SEP + "[탈락] " + currentTurnUser.getUsername() + "님의 체력이 0이 되어 탈락했습니다!");
        }

        nextTurn();
    }

    // ===== 아이템 =====

    // 게임 전에만 아이템을 고를 수 있다
    public synchronized void selectItem(UserService user, String type) {
        if (isGameStarted) {
            user.writeOne(Protocol.ITEM_FAIL + Protocol.SEP + "게임 중에는 아이템을 바꿀 수 없습니다.");
            return;
        }
        if (!type.equals(Protocol.ITEM_HEAL) && !type.equals(Protocol.ITEM_HINT) && !type.equals(Protocol.ITEM_HALVE)) {
            return;
        }
        user.setItem(type);
        user.writeOne(Protocol.ITEM_SET + Protocol.SEP + type);
    }

    // 게임 중 한 번 사용. 쓸 수 없는 상황이면 이유를 알려 주고 아이템은 남겨 둔다
    public synchronized void useItem(UserService user) {
        String failReason = checkItemUsable(user);
        if (failReason == null) {
            failReason = applyItem(user);
        }
        if (failReason != null) {
            user.writeOne(Protocol.ITEM_FAIL + Protocol.SEP + failReason);
            return;
        }
        user.setItemUsed(true);
        broadcast(Protocol.ITEM_USED + Protocol.SEP + user.getUsername() + Protocol.SEP + user.getItem());
    }

    private String checkItemUsable(UserService user) {
        if (!isGameStarted) return "게임 중에만 아이템을 쓸 수 있습니다.";
        if (!user.isSurviving()) return "탈락해서 아이템을 쓸 수 없습니다.";
        if (user.isItemUsed()) return "아이템은 한 판에 한 번만 쓸 수 있습니다.";
        return null;
    }

    // 아이템 효과를 적용한다. 성공하면 null
    private String applyItem(UserService user) {
        boolean myTurn = users.get(currentTurnIndex) == user;
        switch (user.getItem()) {
            case Protocol.ITEM_HEAL -> {
                if (user.getHp() >= startHp) return "체력이 이미 가득 차 있습니다.";
                user.increaseHp();
                broadcast(Protocol.HP + Protocol.SEP + user.getUsername() + Protocol.SEP + user.getHp());
                broadcast(Protocol.CHAT + Protocol.SEP + "[아이템] " + user.getUsername() + "님이 해체 키트로 체력을 1 회복했습니다.");
            }
            case Protocol.ITEM_HINT -> {
                if (!myTurn) return "탐지기는 내 차례에만 쓸 수 있습니다.";
                char first = currentWord.isEmpty() ? 0 : currentWord.charAt(currentWord.length() - 1);
                String hint = dictionary.findWord(first, usedWords);
                if (hint == null) return "이어 갈 수 있는 단어를 찾지 못했습니다.";
                user.writeOne(Protocol.HINT + Protocol.SEP + hint);
                broadcast(Protocol.CHAT + Protocol.SEP + "[아이템] " + user.getUsername() + "님이 탐지기로 단어를 찾았습니다.");
            }
            case Protocol.ITEM_HALVE -> {
                if (myTurn) return "심지 자르기는 상대 차례에만 쓸 수 있습니다.";
                remainingTime = Math.max(1, remainingTime / 2);
                broadcast(Protocol.TIME + Protocol.SEP + remainingTime);
                broadcast(Protocol.CHAT + Protocol.SEP + "[아이템] " + user.getUsername() + "님이 "
                        + users.get(currentTurnIndex).getUsername() + "님의 심지를 잘랐습니다! (남은 시간 절반)");
            }
            default -> {
                return "알 수 없는 아이템입니다.";
            }
        }
        return null;
    }

    // 살아있는 사람이 1명 이하가 되면 게임 종료
    private boolean checkWinner() {
        UserService winner = null;
        int aliveCount = 0;
        for (UserService u : users) {
            if (u.isSurviving()) {
                aliveCount++;
                winner = u;
            }
        }
        if (aliveCount > 1) return false;

        isGameStarted = false;
        stopTimer();
        if (winner != null) {
            broadcast(Protocol.GAME_OVER + Protocol.SEP + winner.getUsername());
            broadcast(Protocol.CHAT + Protocol.SEP + "=== 게임 종료! 최후의 승자: " + winner.getUsername() + "님 ===");
        }
        onStatusChanged.run();
        return true;
    }

    // ===== 방 정보 조회 (방 목록 표시용) =====

    public int getId() { return id; }
    public String getTitle() { return title; }
    public int getTurnTimeLimit() { return turnTimeLimit; }
    public int getStartHp() { return startHp; }
    public int getMaxPlayers() { return maxPlayers; }
    public int getUserCount() { return users.size(); }
    public boolean isGameStarted() { return isGameStarted; }
}

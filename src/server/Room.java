package server;

import common.Protocol;
import common.WordRule;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Vector;

// 게임 방 하나 (참가자, 끝말잇기 진행, 턴 타이머를 방마다 따로 가짐)
public class Room {
    // 방 정보 (방 만들 때 정해짐)
    private final int id;
    private final String title;
    private final int turnTimeLimit;   // 턴당 제한시간(초): 난이도에 따라 15 / 10 / 5
    private final int startHp;         // 시작 체력
    private final int maxPlayers;      // 최대 인원 (2~4)

    private final WordDictionary dictionary;  // 모든 방이 서버의 사전 하나를 같이 씀
    private final RankingStore ranking;       // 게임이 끝나면 승패 기록
    private final Runnable onStatusChanged;   // 방 상태가 바뀌면 로비 방 목록 갱신
    private final Vector<UserService> users = new Vector<>(); // 참가자 명단 (0번이 방장)

    // 끝말잇기 게임 상태
    private String currentWord = "";
    private final HashSet<String> usedWords = new HashSet<>();
    private int currentTurnIndex = 0;
    private final List<String> startedPlayers = new ArrayList<>(); // 이번 판을 시작한 사람들 (중간에 나가도 패로 기록하기 위함)
    private volatile boolean isGameStarted = false;

    // 턴 타이머
    private Thread timerThread;
    private volatile boolean timerRunning = false;
    private int remainingTime;   // 지금 턴의 남은 초 (심지 자르기 아이템이 절반으로 줄임)

    public Room(int id, String title, int turnTimeLimit, int startHp, int maxPlayers,
                WordDictionary dictionary, RankingStore ranking, Runnable onStatusChanged) {
        this.id = id;
        this.title = title;
        this.turnTimeLimit = turnTimeLimit;
        this.startHp = startHp;
        this.maxPlayers = maxPlayers;
        this.dictionary = dictionary;
        this.ranking = ranking;
        this.onStatusChanged = onStatusChanged;
    }

    // ===== 입장 / 퇴장 =====

    // 게임 중이 아니고 자리가 남아 있으면 입장
    // 확인하는 사이에 게임이 시작되거나 자리가 차지 않게 확인이랑 입장을 한 번에 처리
    // ROOM_JOINED를 먼저 보내야 게임 화면으로 바뀐 다음에 입장 알림이랑 명단을 받음
    public synchronized boolean tryAddUser(UserService user) {
        if (isGameStarted || users.size() >= maxPlayers) return false;

        user.writeOne(Protocol.make(Protocol.ROOM_JOINED, id, title, turnTimeLimit, startHp, maxPlayers));
        users.add(user);
        user.setRoom(this);
        user.setHp(startHp);
        user.setReady(false);
        user.writeOne(Protocol.make(Protocol.ITEM_SET, user.getItem())); // 새 방에서도 고른 아이템 그대로
        notice("[입장] " + user.getUsername() + "님이 들어왔습니다. ("
                + users.size() + "/" + maxPlayers + ")");
        broadcastPlayers();
        return true;
    }

    // 방 나가기 (게임 중에 나가면 턴 번호도 같이 맞춰 줌)
    public synchronized void removeUser(UserService user) {
        int leftIndex = users.indexOf(user); // 지우고 나면 몇 번째였는지 모르니까 미리 저장
        if (leftIndex < 0) return;

        users.remove(leftIndex);
        user.setRoom(null);
        user.setReady(false);
        if (!users.isEmpty()) users.get(0).setReady(false); // 방장이 나가서 다음 사람이 방장이 되면 준비 표시를 지움
        notice("[퇴장] " + user.getUsername() + "님이 나갔습니다.");
        broadcastPlayers();

        if (isGameStarted) {
            handleLeaveDuringGame(leftIndex);
        }
    }

    // 게임 중에 누가 나갔을 때 턴 번호 맞추기 (혼자 남으면 게임 끝)
    private void handleLeaveDuringGame(int leftIndex) {
        if (checkWinner()) return;

        if (leftIndex < currentTurnIndex) {
            currentTurnIndex--;          // 지금 턴인 사람보다 앞사람이 나가면 한 칸씩 당겨지니까 하나 줄임
        } else if (leftIndex == currentTurnIndex) {
            currentTurnIndex--;          // 턴인 사람이 나가면 nextTurn()에서 +1 하니까 미리 하나 줄여 둠
            nextTurn();
        }
    }

    public synchronized boolean isEmpty() {
        return users.isEmpty();
    }

    // 방 사람들에게 메시지 전송
    // 타이머 스레드도 부르니까 보내는 도중에 누가 나가도 괜찮게 명단을 복사해서 보냄
    public void broadcast(String msg) {
        for (UserService user : users.toArray(new UserService[0])) {
            user.writeOne(msg);
        }
    }

    // 채팅창에 보일 서버 알림을 방 사람 모두에게
    private void notice(String text) {
        broadcast(chat(text));
    }

    // 한 사람에게만 보낼 채팅 메시지
    private static String chat(String text) {
        return Protocol.make(Protocol.CHAT, text);
    }

    // 참가자 명단을 방 사람들에게 보냄 (맨 앞이 방장)
    private void broadcastPlayers() {
        StringBuilder names = new StringBuilder();
        StringBuilder chars = new StringBuilder();
        StringBuilder ready = new StringBuilder();
        for (UserService u : users) {
            if (names.length() > 0) {
                names.append(',');
                chars.append(',');
                ready.append(',');
            }
            names.append(u.getUsername());
            chars.append(u.getCharacter());
            ready.append(u.isReady() ? 1 : 0);
        }
        broadcast(Protocol.make(Protocol.PLAYERS, names, chars, ready));
    }

    // [준비]를 누를 때마다 준비 / 준비 취소
    public synchronized void toggleReady(UserService user) {
        if (isGameStarted || users.isEmpty()) return;
        if (users.get(0) == user) {
            user.writeOne(chat("[알림] 방장은 준비 없이 [게임 시작]을 누르면 됩니다."));
            return;
        }
        user.setReady(!user.isReady());
        broadcastPlayers();
    }

    // 방장 말고 다른 사람이 모두 준비했는지
    private boolean allReady() {
        for (int i = 1; i < users.size(); i++) {
            if (!users.get(i).isReady()) return false;
        }
        return true;
    }

    // 누가 캐릭터를 바꾸면 명단을 다시 보냄
    public synchronized void characterChanged() {
        broadcastPlayers();
    }

    // ===== 게임 진행 =====

    public synchronized void startGame(UserService requester) {
        if (isGameStarted) return;
        if (users.isEmpty() || users.get(0) != requester) {
            requester.writeOne(chat("[알림] 방장만 게임을 시작할 수 있습니다."));
            return;
        }
        if (users.size() < 2) {
            requester.writeOne(chat("[알림] 2명 이상 모여야 시작할 수 있습니다."));
            return;
        }
        if (!allReady()) {
            requester.writeOne(chat("[알림] 모든 참가자가 [준비]를 눌러야 시작할 수 있습니다."));
            return;
        }

        isGameStarted = true;
        currentWord = "";
        usedWords.clear();
        currentTurnIndex = 0;
        startedPlayers.clear();
        for (UserService user : users) {
            startedPlayers.add(user.getUsername());
            user.setReady(false); // 다음 판은 다시 준비해야 함
        }

        // 모든 사람 체력과 아이템 초기화하고 알림
        for (UserService user : users) {
            user.setHp(startHp);
            user.setItemUsed(false);
            broadcast(Protocol.make(Protocol.HP, user.getUsername(), user.getHp()));
        }

        UserService firstUser = users.get(currentTurnIndex);
        notice("=== 끝말잇기 게임이 시작되었습니다! ===");
        broadcast(Protocol.make(Protocol.TURN, firstUser.getUsername()));
        notice("[턴 안내] " + firstUser.getUsername() + "님의 차례입니다. 첫 단어를 입력하세요!");

        startTurnTimer();
        onStatusChanged.run();
    }

    // 단어 판정 (오답이면 경고만 주고, 체력은 시간이 다 됐을 때만 깎음)
    public synchronized void processWord(UserService sender, String word) {
        if (!isGameStarted) {
            sender.writeOne(chat("[알림] 게임이 아직 시작되지 않았습니다."));
            return;
        }

        UserService currentTurnUser = users.get(currentTurnIndex);
        if (sender != currentTurnUser) {
            sender.writeOne(chat("[경고] 지금은 " + currentTurnUser.getUsername() + "님의 차례입니다!"));
            return;
        }

        word = word.trim();
        String failReason = validateWord(word);
        if (failReason != null) {
            sender.writeOne(Protocol.make(Protocol.RESULT, "FAIL", failReason));
            return;
        }

        usedWords.add(word);
        currentWord = word;
        broadcast(Protocol.make(Protocol.RESULT, "OK", sender.getUsername(), word));

        nextTurn();
    }

    // 끝말잇기 규칙 검사 (통과하면 null, 아니면 실패 이유)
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

    // 다음 살아있는 사람에게 턴 넘기기
    private void nextTurn() {
        stopTimer();

        if (checkWinner()) return;

        int count = 0;
        do {
            currentTurnIndex = (currentTurnIndex + 1) % users.size();
            count++;
        } while (!users.get(currentTurnIndex).isSurviving() && count <= users.size());

        UserService nextUser = users.get(currentTurnIndex);
        broadcast(Protocol.make(Protocol.TURN, nextUser.getUsername()));

        if (currentWord.isEmpty()) {
            notice("[턴 안내] 다음 차례는 " + nextUser.getUsername() + "님입니다. 첫 단어를 입력하세요!");
        } else {
            char nextChar = currentWord.charAt(currentWord.length() - 1);
            notice("[턴 안내] 다음 차례는 " + nextUser.getUsername() + "님입니다. ('" + WordRule.startLetters(nextChar) + "'(으)로 시작)");
        }

        startTurnTimer();
    }

    // 턴 타이머 시작 (1초마다 남은 시간 전송, 0초면 시간 초과 처리)
    private void startTurnTimer() {
        stopTimer();
        timerRunning = true;

        remainingTime = turnTimeLimit;
        timerThread = new Thread(() -> {
            while (timerRunning) {
                broadcast(Protocol.make(Protocol.TIME, getRemainingTime()));
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return; // 단어를 맞히거나 턴이 바뀌어서 stopTimer()로 멈춘 경우
                }
                if (tickTimer() <= 0) break;
            }

            if (timerRunning) {
                handleTimeOver();
            }
        });
        timerThread.setDaemon(true); // 서버가 꺼지면 타이머도 같이 꺼지게
        timerThread.start();
    }

    // 남은 시간 읽기 (아이템 사용과 동시에 바뀔 수 있어서 synchronized)
    private synchronized int getRemainingTime() {
        return remainingTime;
    }

    // 남은 시간 1초 감소 (아이템 사용과 동시에 바뀔 수 있어서 synchronized)
    private synchronized int tickTimer() {
        if (Thread.currentThread() != timerThread) return 0; // 이미 다음 턴 타이머로 바뀌었으면 시간을 안 줄임
        return --remainingTime;
    }

    // 타이머 중지 (sleep 중인 타이머를 interrupt로 깨움)
    private void stopTimer() {
        timerRunning = false;
        if (timerThread != null) {
            timerThread.interrupt();
            timerThread = null;
        }
    }

    // 시간 초과 처리: 체력 -1 후 다음 턴 (정답 처리와 동시에 실행되지 않게 synchronized)
    private synchronized void handleTimeOver() {
        if (Thread.currentThread() != timerThread) return; // 정답이랑 0초가 겹쳐서 이미 다음 턴 타이머로 바뀌었으면 이전 타이머는 그냥 끝냄
        if (!isGameStarted || users.isEmpty()) return;

        UserService currentTurnUser = users.get(currentTurnIndex);
        notice("[시간 초과] " + currentTurnUser.getUsername() + "님이 시간 내에 단어를 입력하지 못했습니다!");

        currentTurnUser.decreaseHp();
        broadcast(Protocol.make(Protocol.HP, currentTurnUser.getUsername(), currentTurnUser.getHp()));

        if (!currentTurnUser.isSurviving()) {
            notice("[탈락] " + currentTurnUser.getUsername() + "님의 체력이 0이 되어 탈락했습니다!");
        }

        nextTurn();
    }

    // ===== 아이템 =====

    // 게임 전에만 아이템을 고를 수 있음
    public synchronized void selectItem(UserService user, String type) {
        if (isGameStarted) {
            user.writeOne(Protocol.make(Protocol.ITEM_FAIL, "게임 중에는 아이템을 바꿀 수 없습니다."));
            return;
        }
        if (user.isReady()) {
            user.writeOne(Protocol.make(Protocol.ITEM_FAIL, "[준비 취소]를 누른 뒤 아이템을 바꿀 수 있습니다."));
            return;
        }
        if (!type.equals(Protocol.ITEM_HEAL) && !type.equals(Protocol.ITEM_HINT) && !type.equals(Protocol.ITEM_HALVE)) {
            return;
        }
        user.setItem(type);
        user.writeOne(Protocol.make(Protocol.ITEM_SET, type));
    }

    // 게임 중에 한 번 아이템 사용 (못 쓰는 상황이면 이유를 알려 주고 아이템은 남겨 둠)
    public synchronized void useItem(UserService user) {
        String failReason = checkItemUsable(user);
        if (failReason == null) {
            failReason = applyItem(user);
        }
        if (failReason != null) {
            user.writeOne(Protocol.make(Protocol.ITEM_FAIL, failReason));
            return;
        }
        user.setItemUsed(true);
        broadcast(Protocol.make(Protocol.ITEM_USED, user.getUsername(), user.getItem()));
    }

    private String checkItemUsable(UserService user) {
        if (!isGameStarted) return "게임 중에만 아이템을 쓸 수 있습니다.";
        if (!user.isSurviving()) return "탈락해서 아이템을 쓸 수 없습니다.";
        if (user.isItemUsed()) return "아이템은 한 판에 한 번만 쓸 수 있습니다.";
        return null;
    }

    // 아이템 효과 적용 (성공하면 null)
    private String applyItem(UserService user) {
        boolean myTurn = users.get(currentTurnIndex) == user;
        switch (user.getItem()) {
            case Protocol.ITEM_HEAL -> {
                if (user.getHp() >= startHp) return "체력이 이미 가득 차 있습니다.";
                user.increaseHp();
                broadcast(Protocol.make(Protocol.HP, user.getUsername(), user.getHp()));
                notice("[아이템] " + user.getUsername() + "님이 해체 키트로 체력을 1 회복했습니다.");
            }
            case Protocol.ITEM_HINT -> {
                if (!myTurn) return "탐지기는 내 차례에만 쓸 수 있습니다.";
                char first = currentWord.isEmpty() ? 0 : currentWord.charAt(currentWord.length() - 1);
                String hint = dictionary.findWord(first, usedWords);
                if (hint == null) return "이어 갈 수 있는 단어를 찾지 못했습니다.";
                user.writeOne(Protocol.make(Protocol.HINT, hint));
                notice("[아이템] " + user.getUsername() + "님이 탐지기로 단어를 찾았습니다.");
            }
            case Protocol.ITEM_HALVE -> {
                if (myTurn) return "심지 자르기는 상대 차례에만 쓸 수 있습니다.";
                remainingTime = Math.max(1, remainingTime / 2);
                broadcast(Protocol.make(Protocol.TIME, remainingTime));
                notice("[아이템] " + user.getUsername() + "님이 "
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
            ranking.recordGame(winner.getUsername(), startedPlayers);
            broadcast(Protocol.make(Protocol.GAME_OVER, winner.getUsername()));
            notice("=== 게임 종료! 최후의 승자: " + winner.getUsername() + "님 ===");
        }
        broadcastPlayers(); // 준비 표시가 다 풀린 명단 전송
        onStatusChanged.run();
        return true;
    }

    // ===== 방 정보 (방 목록 표시용) =====

    public int getId() { return id; }
    public String getTitle() { return title; }
    public int getTurnTimeLimit() { return turnTimeLimit; }
    public int getStartHp() { return startHp; }
    public int getMaxPlayers() { return maxPlayers; }
    public int getUserCount() { return users.size(); }
    public boolean isGameStarted() { return isGameStarted; }
}

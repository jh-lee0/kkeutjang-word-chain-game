package common;

public class Protocol {
    public static final int PORT = 30000; // 포트 번호
    public static final String SEP = "|"; // 메시지를 나누는 구분자

    // 메시지 종류 (클라이언트 -> 서버)
    public static final String JOIN = "JOIN";               // 접속 후 닉네임 등록 (JOIN|닉네임|캐릭터번호)
    public static final String WORD = "WORD";
    public static final String CHAT = "CHAT";
    public static final String START = "START"; // 게임 시작 요청 (방장만, 다른 참가자가 모두 준비했을 때)
    public static final String READY = "READY"; // 준비 / 준비 취소 (방장이 아닌 참가자, 누를 때마다 바뀜)
    public static final String ROOM_LIST = "ROOM_LIST";     // 방 목록 요청 (서버 -> 클라이언트 응답에도 같은 이름 사용)
    public static final String CREATE_ROOM = "CREATE_ROOM"; // 방 만들기 (CREATE_ROOM|제목|제한시간|체력|최대인원)
    public static final String JOIN_ROOM = "JOIN_ROOM";     // 방 입장 (JOIN_ROOM|방번호)
    public static final String LEAVE_ROOM = "LEAVE_ROOM";   // 방 나가기
    public static final String ITEM_SELECT = "ITEM_SELECT"; // 게임 전 아이템 고르기 (ITEM_SELECT|종류)
    public static final String ITEM_USE = "ITEM_USE";       // 게임 중 아이템 사용 (한 판에 한 번)
    public static final String CHARACTER = "CHARACTER";     // 캐릭터 바꾸기 (CHARACTER|번호, 0~3)
    public static final String RANKING = "RANKING";         // 랭킹 요청 (서버 -> 클라이언트 응답에도 같은 이름 사용)
    // RANKING|내순위|내승|내패|이름,승,패;이름,승,패;...  (승 많은 순 상위 10명, 기록이 없으면 내순위 0)

    // 메시지 종류 (서버 -> 클라이언트)
    public static final String WELCOME = "WELCOME"; // 접속 승인 (WELCOME|서버가 확정한 닉네임)
    public static final String JOIN_FAIL = "JOIN_FAIL"; // 접속 거절 (JOIN_FAIL|이유), 이미 접속 중인 닉네임 등
    public static final String RESULT  = "RESULT"; // 단어 판정 결과 (RESULT|OK|이름|단어  또는  RESULT|FAIL|이유)
    public static final String TURN = "TURN"; // 현재 누구의 턴인지
    public static final String TIME = "TIME"; // 남은 제한시간 초 (TIME|초)
    public static final String HP = "HP"; // 체력 변경 알림 (HP|닉네임|체력)
    public static final String GAME_OVER = "GAME_OVER"; // 게임 종료 및 승자 알림 (GAME_OVER|승리자)
    // ROOM_LIST|번호,제목,제한시간,체력,인원,최대인원,게임중여부;번호,제목,...  (방이 없으면 ROOM_LIST|)
    public static final String ROOM_JOINED = "ROOM_JOINED"; // 입장 성공 (ROOM_JOINED|번호|제목|제한시간|체력|최대인원)
    public static final String ROOM_FAIL = "ROOM_FAIL";     // 만들기/입장 실패 (ROOM_FAIL|이유)
    public static final String ROOM_LEFT = "ROOM_LEFT";     // 방에서 나와 로비로 돌아감
    public static final String PLAYERS = "PLAYERS";         // 방 참가자 명단 (PLAYERS|이름1,이름2,...|캐릭터1,캐릭터2,...|준비1,준비2,...  준비는 1/0)
    public static final String ITEM_SET = "ITEM_SET";       // 내 아이템이 정해짐 (ITEM_SET|종류)
    public static final String ITEM_USED = "ITEM_USED";     // 누가 아이템을 씀 (ITEM_USED|이름|종류)
    public static final String ITEM_FAIL = "ITEM_FAIL";     // 아이템을 쓸 수 없음 (ITEM_FAIL|이유)
    public static final String HINT = "HINT";               // 힌트 아이템 결과, 쓴 사람에게만 (HINT|단어)

    // 아이템 종류
    public static final String ITEM_HEAL = "HEAL";   // 해체 키트: 체력 +1
    public static final String ITEM_HINT = "HINT";   // 탐지기: 이어 갈 수 있는 단어 하나 보기
    public static final String ITEM_HALVE = "HALVE"; // 심지 자르기: 지금 차례인 상대의 남은 시간 절반

    public static final int CHARACTER_COUNT = 4; // 고를 수 있는 캐릭터 수 (0 ~ 3)

    private Protocol() {} // 생성자를 private로 막아 객체 생성을 막는다

    // 명령과 값들을 구분자로 이어서 메시지 한 줄로 만듦 (예: make(HP, "철수", 2) → "HP|철수|2")
    public static String make(String cmd, Object... fields) {
        StringBuilder sb = new StringBuilder(cmd);
        for (Object f : fields) {
            sb.append(SEP).append(f);
        }
        return sb.toString();
    }
}

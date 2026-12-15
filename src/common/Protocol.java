package common;

public class Protocol {
    public static final int PORT = 30000; // 포트 번호
    public static final String SEP = "|"; // 메시지를 나누는 구분자

    // 메시지 종류 (클라이언트 -> 서버)
    public static final String JOIN = "JOIN";
    public static final String WORD = "WORD";
    public static final String CHAT = "CHAT";
    public static final String START = "START"; // 게임 시작 요청
    public static final String ROOM_LIST = "ROOM_LIST";     // 방 목록 요청 (서버 -> 클라이언트 응답에도 같은 이름 사용)
    public static final String CREATE_ROOM = "CREATE_ROOM"; // 방 만들기 (CREATE_ROOM|제목|제한시간|체력|최대인원)
    public static final String JOIN_ROOM = "JOIN_ROOM";     // 방 입장 (JOIN_ROOM|방번호)
    public static final String LEAVE_ROOM = "LEAVE_ROOM";   // 방 나가기

    // 메시지 종류 (서버 -> 클라이언트)
    public static final String WELCOME = "WELCOME"; // 접속 승인 (WELCOME|서버가 확정한 닉네임)
    public static final String RESULT  = "RESULT"; // 단어 판정 결과 (RESULT|OK|이름|단어  또는  RESULT|FAIL|이유)
    public static final String TURN = "TURN"; // 현재 누구의 턴인지
    public static final String TIME = "TIME"; // 남은 제한시간 초 (TIME|초)
    public static final String HP = "HP"; // 체력 변경 알림 (HP|닉네임|체력)
    public static final String GAME_OVER = "GAME_OVER"; // 게임 종료 및 승자 알림 (GAME_OVER|승리자)
    // ROOM_LIST|번호,제목,제한시간,체력,인원,최대인원,게임중여부;번호,제목,...  (방이 없으면 ROOM_LIST|)
    public static final String ROOM_JOINED = "ROOM_JOINED"; // 입장 성공 (ROOM_JOINED|번호|제목|제한시간|체력|최대인원)
    public static final String ROOM_FAIL = "ROOM_FAIL";     // 만들기/입장 실패 (ROOM_FAIL|이유)
    public static final String ROOM_LEFT = "ROOM_LEFT";     // 방에서 나와 로비로 돌아감
    public static final String PLAYERS = "PLAYERS";         // 방 참가자 명단 (PLAYERS|이름1,이름2,...)

    private Protocol() {} // 생성자를 private로 막아 객체 생성을 막는다
}

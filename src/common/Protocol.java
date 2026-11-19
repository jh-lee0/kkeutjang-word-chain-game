package common;

public class Protocol {
    public static final int PORT = 30000; // 포트 번호
    public static final String SEP = "|"; // 메시지를 나누는 구분자

    // 메시지 종류 (클라이언트 -> 서버)
    public static final String JOIN = "JOIN";
    public static final String WORD = "WORD";
    public static final String CHAT = "CHAT";
    public static final String START = "START"; // 게임 시작 요청

    // 메시지 종류 (서버 -> 클라이언트)
    public static final String WELCOME = "WELCOME"; 
    public static final String RESULT  = "RESULT"; // 단어의 존재여부 판정 결과
    public static final String TURN = "TURN"; // 현재 누구의 턴인지

    private Protocol() {} // 생성자를 private로 막아 객체 생성을 막는다
}

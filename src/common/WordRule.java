package common;

/**
 * 두음법칙. 앞 단어가 '차량'으로 끝나면 '량'뿐 아니라 '양'으로 시작해도 된다.
 * 서버(단어 판정, 힌트)와 클라이언트(안내 문구)가 같이 쓴다.
 *
 * 한글 글자 하나는 (초성 * 588) + (중성 * 28) + 종성 + 0xAC00 으로 만들어져 있어서,
 * 초성만 바꿔 다시 조합하면 두음법칙을 적용한 글자를 얻을 수 있다.
 */
public final class WordRule {
    private static final int BASE = 0xAC00;
    private static final int NIEUN = 2, RIEUL = 5, IEUNG = 11;     // 초성 번호: ㄴ, ㄹ, ㅇ
    // ㅑ ㅒ ㅕ ㅖ ㅛ ㅠ ㅣ: 이 모음 앞의 ㄴ, ㄹ은 ㅇ으로 바뀐다 (녀→여, 량→양, 리→이)
    private static final int[] Y_VOWELS = {2, 3, 6, 7, 12, 17, 20};

    private WordRule() {}

    // 두음법칙을 적용한 글자. 바뀌지 않으면 그대로 돌려준다
    public static char dueum(char c) {
        if (c < BASE || c > 0xD7A3) return c;
        int code = c - BASE;
        int initial = code / 588, medial = (code % 588) / 28, fin = code % 28;
        if (initial != NIEUN && initial != RIEUL) return c;

        int newInitial;
        if (isYVowel(medial)) newInitial = IEUNG;          // 녀, 려 → 여
        else if (initial == RIEUL) newInitial = NIEUN;     // 라, 로 → 나, 노
        else return c;                                     // 나, 노 등은 그대로
        return (char) (BASE + newInitial * 588 + medial * 28 + fin);
    }

    private static boolean isYVowel(int medial) {
        for (int v : Y_VOWELS) {
            if (v == medial) return true;
        }
        return false;
    }

    // 앞 단어 끝 글자(last) 다음에 first로 시작해도 되는지
    public static boolean canFollow(char last, char first) {
        return first == last || first == dueum(last);
    }

    // 안내 문구용: "량(양)" 또는 바뀌지 않으면 "자"
    public static String startLetters(char last) {
        char d = dueum(last);
        return d == last ? String.valueOf(last) : last + "(" + d + ")";
    }
}

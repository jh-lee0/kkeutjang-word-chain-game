package server;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

public class WordDictionary {
    // 1. 단어들을 담아둘 고속 검색 바구니
    private HashSet<String> words = new HashSet<>();

    /**
     * 2. 파일에서 단어 목록을 읽어와 HashSet에 저장하는 메서드
     * @param filePath 단어 파일 경로 (예: "data/words.txt")
     * @return 성공 여부 (true/false)
     */
    public boolean loadDictionary(String filePath) {
        words.clear(); // 기존 단어가 있다면 비우기

        // 한글이 깨지지 않도록 반드시 StandardCharsets.UTF_8 지정
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(filePath), StandardCharsets.UTF_8))) {
            
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim(); // 앞뒤 공백 제거
                
                // 끝말잇기 단어는 2글자 이상 단어만 인정
                if (line.length() >= 2) {
                    words.add(line);
                }
            }
            System.out.println("단어 사전 로드 성공! 총 등록 단어 수: " + words.size() + "개");
            return true;

        } catch (Exception e) {
            System.out.println("단어 사전 파일 로드 실패: " + e.getMessage());
            return false;
        }
    }

    /**
     * 3. 사용자가 입력한 단어가 사전에 있는지 판정하는 메서드
     * @param word 검사할 단어 (예: "사과")
     * @return 사전에 있으면 true, 없으면 false
     */
    public boolean contains(String word) {
        if (word == null) return false;
        return words.contains(word.trim());
    }

    /**
     * 4. 현재 사전에 로드된 단어의 총 개수를 반환
     *    서버가 켜질 때 단어 파일이 제대로 읽혔는지 확인 - 읽힌 단어가 0개라면 경로에 문제
     */
    public int getWordCount() {
        return words.size();
    }

    /**
     * 5. 힌트 아이템용: first 글자로 시작하고 아직 안 쓴 단어 하나를 찾는다 (first가 0이면 아무 단어)
     * @return 찾은 단어, 없으면 null
     */
    public String findWord(char first, Set<String> usedWords) {
        for (String w : words) {
            if ((first == 0 || w.charAt(0) == first) && !usedWords.contains(w)) {
                return w;
            }
        }
        return null;
    }
}

package server;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 닉네임별 승/패 기록. 서버 폴더의 텍스트 파일에 "닉네임,승,패" 한 줄씩 저장해서 서버를 껐다 켜도 남는다.
 * 계정이 없으므로 같은 닉네임이면 같은 사람으로 본다.
 *
 * 여러 방의 타이머 스레드와 사용자 스레드가 동시에 기록하거나 읽으므로 메서드를 synchronized로 막는다.
 */
public class RankingStore {
    private static final int TOP_COUNT = 10; // 랭킹 화면에 보여 줄 인원

    private final String filePath;
    private final Map<String, int[]> records = new HashMap<>(); // 닉네임 → {승, 패}

    public RankingStore(String filePath) {
        this.filePath = filePath;
    }

    // 서버 시작 때 한 번 읽는다. 파일이 없으면 기록 없이 시작한다
    public synchronized void load() {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(filePath), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] f = line.split(",");
                if (f.length < 3) continue;
                try {
                    records.put(f[0], new int[]{Integer.parseInt(f[1].trim()), Integer.parseInt(f[2].trim())});
                } catch (NumberFormatException ignored) {
                    // 망가진 줄은 건너뛴다
                }
            }
            System.out.println("랭킹 기록 " + records.size() + "명을 불러왔습니다.");
        } catch (IOException e) {
            System.out.println("랭킹 파일이 없어 새로 시작합니다: " + filePath);
        }
    }

    // 한 판이 끝나면 승자는 승 +1, 같이 시작한 나머지는 패 +1 하고 바로 파일에 저장한다
    public synchronized void recordGame(String winner, List<String> players) {
        for (String name : players) {
            int[] r = records.computeIfAbsent(name, k -> new int[2]);
            if (name.equals(winner)) r[0]++;
            else r[1]++;
        }
        save();
    }

    private void save() {
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(filePath), StandardCharsets.UTF_8))) {
            for (Map.Entry<String, int[]> e : records.entrySet()) {
                pw.println(e.getKey() + "," + e.getValue()[0] + "," + e.getValue()[1]);
            }
        } catch (IOException e) {
            System.out.println("랭킹 저장 실패: " + e.getMessage());
        }
    }

    /**
     * 랭킹 응답 본문: 내순위|내승|내패|이름,승,패;이름,승,패;...
     * 승이 많은 순, 같으면 패가 적은 순. 기록이 없으면 내 순위는 0
     */
    public synchronized String buildRanking(String me) {
        List<String> names = new ArrayList<>(records.keySet());
        names.sort((a, b) -> {
            int[] ra = records.get(a), rb = records.get(b);
            if (ra[0] != rb[0]) return rb[0] - ra[0];
            if (ra[1] != rb[1]) return ra[1] - rb[1];
            return a.compareTo(b);
        });

        int[] mine = records.getOrDefault(me, new int[2]);
        StringBuilder sb = new StringBuilder();
        sb.append(names.indexOf(me) + 1).append('|').append(mine[0]).append('|').append(mine[1]).append('|');
        for (int i = 0; i < Math.min(TOP_COUNT, names.size()); i++) {
            int[] r = records.get(names.get(i));
            if (i > 0) sb.append(';');
            sb.append(names.get(i)).append(',').append(r[0]).append(',').append(r[1]);
        }
        return sb.toString();
    }
}

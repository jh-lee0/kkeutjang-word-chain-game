package client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.awt.Window;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * 랭킹 창. 열 때 서버에 RANKING을 요청하고, 응답이 오면 showRanking으로 표를 채운다.
 * 승이 많은 순으로 상위 10명과 내 기록을 보여 준다.
 */
public class RankingDialog extends PixelDialog {
    private final JPanel table = new JPanel(new GridLayout(0, 1, 0, 2));
    private final JLabel lblMine = Theme.label("불러오는 중...", Theme.BODY_BOLD, Theme.ACCENT);

    public RankingDialog(Window owner) {
        super(owner, "랭킹", Theme.ACCENT, 460, 560);
        table.setOpaque(false);
        body.add(table, BorderLayout.NORTH);
        body.add(lblMine, BorderLayout.SOUTH);
    }

    // RANKING 본문: 내순위|내승|내패|이름,승,패;이름,승,패;...
    public void showRanking(String data, String me) {
        String[] f = data.split("\\|", 4);
        if (f.length < 4) return;

        table.removeAll();
        table.add(row("순위", "닉네임", "승", "패", "승률", Theme.TEXT_MUTED));
        String[] entries = f[3].isEmpty() ? new String[0] : f[3].split(";");
        for (int i = 0; i < entries.length; i++) {
            String[] e = entries[i].split(",");
            if (e.length < 3) continue;
            int win = Integer.parseInt(e[1]), lose = Integer.parseInt(e[2]);
            Color color = e[0].equals(me) ? Theme.ACCENT : i == 0 ? Theme.PRIMARY : Theme.TEXT;
            table.add(row(String.valueOf(i + 1), e[0], win + "승", lose + "패", rate(win, lose), color));
        }
        if (entries.length == 0) {
            table.add(Theme.label("아직 기록이 없습니다. 첫 승리의 주인공이 되어 보세요!", Theme.BODY, Theme.TEXT_MUTED));
        }

        int myRank = Integer.parseInt(f[0]), myWin = Integer.parseInt(f[1]), myLose = Integer.parseInt(f[2]);
        lblMine.setText(myRank == 0
                ? "내 기록: 아직 없음 (한 판을 끝까지 하면 기록됩니다)"
                : "내 기록: " + myRank + "위  " + myWin + "승 " + myLose + "패  승률 " + rate(myWin, myLose));
        table.revalidate();
        table.repaint();
    }

    private static String rate(int win, int lose) {
        return win + lose == 0 ? "-" : Math.round(win * 100.0 / (win + lose)) + "%";
    }

    private static JPanel row(String rank, String name, String win, String lose, String rate, Color color) {
        JPanel p = new JPanel(new BorderLayout(10, 0));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 4));
        JLabel lblRank = Theme.label(rank, Theme.BODY_BOLD, color);
        lblRank.setPreferredSize(new java.awt.Dimension(40, 22));
        lblRank.setHorizontalAlignment(SwingConstants.CENTER);
        p.add(lblRank, BorderLayout.WEST);
        p.add(Theme.label(name, Theme.BODY_BOLD, color), BorderLayout.CENTER);
        JPanel nums = new JPanel(new GridLayout(1, 3, 6, 0));
        nums.setOpaque(false);
        for (String s : new String[]{win, lose, rate}) {
            JLabel l = Theme.label(s, Theme.BODY, color);
            l.setHorizontalAlignment(SwingConstants.RIGHT);
            nums.add(l);
        }
        nums.setPreferredSize(new java.awt.Dimension(170, 22));
        p.add(nums, BorderLayout.EAST);
        return p;
    }
}

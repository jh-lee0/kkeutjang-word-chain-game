package client;

import common.Protocol;

import java.awt.BorderLayout;
import java.awt.Window;

import javax.swing.BorderFactory;
import javax.swing.JTextArea;

/**
 * 게임 방법 창. 규칙, 폭탄과 체력, 두음법칙, 아이템을 글로 설명한다.
 */
public class HelpDialog extends PixelDialog {

    public HelpDialog(Window owner) {
        super(owner, "게임 방법", Theme.PRIMARY, 520, 640);

        JTextArea text = new JTextArea(buildText());
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(Theme.BODY);
        text.setForeground(Theme.TEXT);
        text.setBackground(Theme.SURFACE_LIGHT);
        text.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 18));
        text.setCaretPosition(0);
        body.add(Theme.scroll(text), BorderLayout.CENTER);
    }

    private static String buildText() {
        return """
                [목표]
                폭탄이 터지기 전에 끝말잇기 단어를 이어 다음 사람에게 넘기세요.
                마지막까지 살아남은 1명이 승리합니다.

                [진행]
                1. [게임 시작]에서 방을 만들거나 방 목록에서 골라 들어갑니다. (2~4명)
                2. 참가자는 아이템을 고르고 [준비]를 누르고, 모두 준비하면 방장이 [게임 시작]을 누릅니다.
                3. 폭탄을 받은 사람이 단어를 입력하고 Enter를 누릅니다.
                4. 맞으면 폭탄이 다음 사람에게 날아갑니다.

                [단어 규칙]
                - 앞 단어의 끝 글자로 시작하는 단어 (첫 단어는 자유)
                - 2글자 이상, 사전에 있는 단어
                - 이번 판에 이미 나온 단어는 다시 쓸 수 없습니다
                - 두음법칙을 인정합니다. 예) 차량 → 양파, 노래 → 내일

                [폭탄과 체력]
                - 방마다 정한 제한시간(15초 / 10초 / 5초) 안에 단어를 내야 합니다.
                - 틀린 단어는 경고만 받고 시간 안에 다시 낼 수 있습니다.
                - 시간이 다 되면 폭탄이 터져 체력이 1 줄고 차례가 넘어갑니다.
                - 체력이 0이 되면 탈락해 유령이 됩니다.

                [아이템] 게임 전에 하나를 고르고, 한 판에 한 번 씁니다.
                - %s: %s
                - %s: %s
                - %s: %s
                """.formatted(
                Items.name(Protocol.ITEM_HEAL), Items.description(Protocol.ITEM_HEAL),
                Items.name(Protocol.ITEM_HINT), Items.description(Protocol.ITEM_HINT),
                Items.name(Protocol.ITEM_HALVE), Items.description(Protocol.ITEM_HALVE));
    }
}

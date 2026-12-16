package client;

import common.Protocol;

/**
 * 아이템 종류(Protocol.ITEM_*)를 화면에 보여 줄 이름과 설명으로 바꾼다.
 * 아이콘 그림은 img 폴더의 heal.png, hint.png, halve.png를 쓴다.
 */
public final class Items {
    private Items() {}

    public static String name(String type) {
        return switch (type) {
            case Protocol.ITEM_HEAL -> "해체 키트";
            case Protocol.ITEM_HINT -> "탐지기";
            case Protocol.ITEM_HALVE -> "심지 자르기";
            default -> type;
        };
    }

    public static String description(String type) {
        return switch (type) {
            case Protocol.ITEM_HEAL -> "체력을 1 회복합니다. 아무 때나 사용";
            case Protocol.ITEM_HINT -> "이어 갈 단어를 하나 알려 줍니다. 내 차례에 사용";
            case Protocol.ITEM_HALVE -> "상대의 남은 시간을 절반으로 줄입니다. 상대 차례에 사용";
            default -> "";
        };
    }
}

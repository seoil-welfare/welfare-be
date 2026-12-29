package kr.seoil.welfare.extrafield;

/**
 * 추가 항목 1개를 프론트에 보낼 때의 모양.
 * 예: { "id": "3", "label": "식사량", "order": 1, "active": true }
 */
public record ExtraField(
        String id,          // 항목 번호. 일지의 extraFields 키로 쓴다
        String label,       // 화면·출력 양식에 쓰는 이름
        int order,          // 화면 순서
        boolean active      // false면 새 일지에서는 숨김. 지난 일지의 값은 그대로
) {
}

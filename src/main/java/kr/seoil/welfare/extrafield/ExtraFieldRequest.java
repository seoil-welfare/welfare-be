package kr.seoil.welfare.extrafield;

/**
 * 추가 항목 추가·수정 요청 JSON.
 *  추가 POST: { "label": "식사량" }
 *  수정 PUT : { "label": "식사 상태" } 또는 { "active": false } (둘 다 보내도 됨)
 * 보내지 않은 칸은 null → 그 칸은 바꾸지 않는다.
 */
public record ExtraFieldRequest(
        String label,       // 화면에 보일 이름
        Boolean active      // 숨기기(false) / 다시 보이기(true). 추가할 때는 쓰지 않음
) {
}

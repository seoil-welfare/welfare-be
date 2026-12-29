package kr.seoil.welfare.extrafield;

import java.util.List;
import java.util.Set;

import kr.seoil.welfare.auth.AuthService;
import kr.seoil.welfare.common.ApiException;
import kr.seoil.welfare.common.Roles;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 추가 항목 관리 규칙.
 *
 *  - 조회: 로그인한 직원 누구나 (일지 화면이 쓴다)
 *  - 추가·이름 변경·숨기기: 팀장·국장만
 *  - 지우지 않는다. 숨기면 새 일지에서만 안 보이고 지난 일지의 값은 그대로
 *  - 이름은 출력 양식의 {표시}가 되므로 다른 추가 항목·기본 항목과 겹치면 안 된다
 */
@Service
public class ExtraFieldService {

    /** extra_field.name 칸 길이 (VARCHAR(20)) */
    static final int MAX_LABEL = 20;
    /** 보이는 추가 항목 최대 개수. 일지 화면이 너무 길어지지 않게 */
    static final int MAX_ACTIVE = 20;

    /**
     * 기본 항목이 출력 양식에서 이미 쓰는 이름 (프론트 reportFormFields.ts의 label과 같다).
     * 같은 이름의 추가 항목을 만들면 양식의 {표시}가 어느 값인지 헷갈린다
     */
    static final Set<String> RESERVED = Set.of(
            "이용자이름", "생년월일", "작성자", "연", "월", "일", "요일", "날씨", "온도", "컨디션", "행동건수", "특이사항",
            "활동", "행동기록", "시간", "참여활동", "활동내용", "사전지원", "이용자반응", "긍정행동지원",
            "행동없음표시", "행동있음표시", "도전적행동", "지원방법",
            "주요참여활동", "기록된지원방법", "특이사항요약", "날짜별", "전반기", "후반기",
            "대표활동", "주요지원", "전반반응");

    /** 이름에 쓸 수 없는 글자: 출력 양식 표시 문법({#반복}, {/반복}, {^조건}, 반복.칸)과 겹친다 */
    private static final String FORBIDDEN = "{}#/^.";

    private final ExtraFieldRepository repo;
    private final AuthService authService;

    public ExtraFieldService(ExtraFieldRepository repo, AuthService authService) {
        this.repo = repo;
        this.authService = authService;
    }

    public List<ExtraField> list() {
        return repo.list();
    }

    /** 추가 → 만들어진 항목 (맨 뒤) */
    public ExtraField add(long actorId, ExtraFieldRequest body) {
        checkManager(actorId);
        String label = checkLabel(body == null ? null : body.label(), null);
        if (label == null) {
            throw ApiException.badRequest("추가할 항목 이름을 입력해 주세요.");
        }
        checkActiveLimit();
        try {
            long id = repo.insert(label);
            return repo.find(id).orElseThrow();
        } catch (DuplicateKeyException e) {
            throw duplicate(label);     // 두 명이 같은 이름을 거의 동시에 추가한 경우 (DB 고유 색인이 막음)
        }
    }

    /** 이름 바꾸기·숨기기·다시 보이기 → 바뀐 항목 */
    public ExtraField update(long actorId, String fieldId, ExtraFieldRequest body) {
        checkManager(actorId);
        long id = parseId(fieldId);
        ExtraField current = repo.find(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "찾을 수 없는 추가 항목이에요."));
        if (body == null || (body.label() == null && body.active() == null)) {
            throw ApiException.badRequest("바꿀 이름이나 사용 여부를 보내 주세요.");
        }
        String label = checkLabel(body.label(), current.id());
        if (Boolean.TRUE.equals(body.active()) && !current.active()) {
            checkActiveLimit();
        }
        try {
            repo.update(id, label, body.active());
        } catch (DuplicateKeyException e) {
            throw duplicate(label);
        }
        return repo.find(id).orElseThrow();
    }

    // ------------------------------------------------------------------
    // 도우미
    // ------------------------------------------------------------------

    private void checkManager(long actorId) {
        if (!Roles.isManager(authService.me(actorId).role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "추가 항목은 팀장·국장만 바꿀 수 있어요.");
        }
    }

    private void checkActiveLimit() {
        long active = repo.list().stream().filter(ExtraField::active).count();
        if (active >= MAX_ACTIVE) {
            throw ApiException.badRequest("추가 항목은 " + MAX_ACTIVE + "개까지 보이게 할 수 있어요. 쓰지 않는 항목을 숨겨 주세요.");
        }
    }

    /**
     * 이름 검사 → 앞뒤 공백을 뺀 이름 (보내지 않았으면 null).
     * 띄어쓰기만 다른 이름도 같은 이름으로 본다. selfId: 수정할 때 자기 자신은 비교에서 뺀다.
     */
    private String checkLabel(String raw, String selfId) {
        if (raw == null) {
            return null;
        }
        String label = raw.trim();
        if (label.isEmpty()) {
            throw ApiException.badRequest("항목 이름을 입력해 주세요.");
        }
        if (label.length() > MAX_LABEL) {
            throw ApiException.badRequest("항목 이름은 " + MAX_LABEL + "자까지 쓸 수 있어요.");
        }
        for (char c : label.toCharArray()) {
            if (FORBIDDEN.indexOf(c) >= 0) {
                throw ApiException.badRequest("항목 이름에는 { } # / ^ . 를 쓸 수 없어요.");
            }
        }
        String key = label.replace(" ", "");
        if (RESERVED.contains(key)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EXTRA_FIELD",
                    "'" + label + "'은 일지 기본 항목 이름이라 쓸 수 없어요.");
        }
        for (ExtraField field : repo.list()) {
            if (!field.id().equals(selfId) && field.label().replace(" ", "").equals(key)) {
                throw duplicate(field.label());
            }
        }
        return label;
    }

    private static ApiException duplicate(String label) {
        return new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EXTRA_FIELD", "이미 있는 추가 항목 이름이에요: " + label);
    }

    private static long parseId(String id) {
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "찾을 수 없는 추가 항목이에요.");
        }
    }
}

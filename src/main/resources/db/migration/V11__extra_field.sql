-- 추가 항목: 팀장·국장이 일지에 더하는 글자 입력 칸 (예: 식사량, 보호자 전달사항)
--   부서·기관마다 기록 양식이 달라서, 기본 항목에 없는 칸을 화면에서 만들 수 있게 한다.
--   출력 양식에서는 {항목이름}(띄어쓰기 없이)으로 값을 채운다.
--   지우지 않는다. 숨기면(is_active = FALSE) 새 일지 화면에서만 빠지고, 지난 일지의 값은 그대로 남는다.

CREATE TABLE extra_field (
    field_id   BIGSERIAL   PRIMARY KEY,                    -- 항목 번호. 이름을 바꿔도 그대로라 지난 값이 이어진다
    name       VARCHAR(20) NOT NULL,                       -- 화면과 출력 양식에 쓰는 이름
    sort_order INT         NOT NULL,                       -- 일지 화면 순서 (추가한 순서)
    is_active  BOOLEAN     NOT NULL DEFAULT TRUE,          -- 숨기면 FALSE
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- 띄어쓰기만 다른 이름도 같은 이름으로 본다 (출력 양식 표시가 띄어쓰기를 뺀 이름이라)
CREATE UNIQUE INDEX ux_extra_field_name ON extra_field ((replace(name, ' ', '')));

-- 일지마다 추가 항목에 적은 값. 빈 값은 저장하지 않는다
--   일지를 저장할 때마다 그 일지의 값을 전부 지우고 새로 넣는다 (활동과 같은 방식)
CREATE TABLE daily_log_extra (
    log_id   BIGINT NOT NULL REFERENCES daily_log(log_id) ON DELETE CASCADE,  -- 일지가 지워지면 함께 삭제
    field_id BIGINT NOT NULL REFERENCES extra_field(field_id),
    value    TEXT   NOT NULL,
    PRIMARY KEY (log_id, field_id)
);

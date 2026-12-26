-- =====================================================================
-- V12 오늘 카드 제거
--   V8에서 만든 오늘 카드 표와 칸을 지운다. 기능은 공모전용으로 개발 서버에서만 켜 두었다.
--   V8 파일은 지우지 않는다. 이미 V8을 실행한 DB에서 Flyway 검증이 깨지지 않게 하고,
--   V8을 실행한 적 없는 DB(운영)는 V8이 만들고 V12가 바로 지운다.
-- =====================================================================

-- 카드 (보호자 선택 → 카드 항목 → 카드 순서로 지운다)
DROP TABLE IF EXISTS today_card_pick;
DROP TABLE IF EXISTS today_card_item;
DROP TABLE IF EXISTS today_card;

-- 이용자: 카드 별칭, 보호자 카드 수신 동의
ALTER TABLE client DROP COLUMN IF EXISTS card_nickname;
ALTER TABLE client DROP COLUMN IF EXISTS card_consent;
ALTER TABLE client DROP COLUMN IF EXISTS card_consent_at;

-- 참여 활동: 카드 기본 그림
ALTER TABLE activity_type DROP COLUMN IF EXISTS pictogram;

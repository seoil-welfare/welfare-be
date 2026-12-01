package kr.seoil.welfare.extrafield;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import kr.seoil.welfare.auth.AuthRepository;
import kr.seoil.welfare.auth.AuthService;
import kr.seoil.welfare.common.ApiException;
import kr.seoil.welfare.diary.Catalog;
import kr.seoil.welfare.diary.DiaryRepository;
import kr.seoil.welfare.diary.DiaryService;
import kr.seoil.welfare.diary.dto.DiaryResponse;
import kr.seoil.welfare.diary.dto.SaveDiaryRequest;
import kr.seoil.welfare.staff.StaffQueries;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 추가 항목 — 관리 규칙(권한·이름 검사·숨기기)과 일지 저장·재조회를 실제 PostgreSQL과 운영 마이그레이션으로 확인한다.
 */
class ExtraFieldFlowTest {

    static EmbeddedPostgres pg;
    static JdbcTemplate jdbc;
    static NamedParameterJdbcTemplate named;
    static TransactionTemplate tx;
    static ExtraFieldService fields;
    static DiaryService diaries;

    static final long STAFF = 1;
    static final long LEAD = 2;

    @BeforeAll
    static void database() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        var source = pg.getPostgresDatabase();
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(source);
        named = new NamedParameterJdbcTemplate(source);
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        jdbc.update("INSERT INTO staff (staff_id, login_id, password_hash, name, department, position, role) VALUES "
                + "(1,'qa.staff','unused','담당자','팀','담당자','staff'),"
                + "(2,'qa.lead','unused','팀장님','팀','팀장','teamLead')");
        AuthService auth = new AuthService(new AuthRepository(jdbc), new StaffQueries(jdbc), new BCryptPasswordEncoder());
        fields = new ExtraFieldService(new ExtraFieldRepository(named), auth);
        diaries = new DiaryService(new DiaryRepository(named), new Catalog(jdbc), auth,
                Clock.fixed(Instant.parse("2026-11-07T03:00:00Z"), ZoneId.of("Asia/Seoul")));
    }

    @AfterAll
    static void stop() throws Exception {
        if (pg != null) pg.close();
    }

    @BeforeEach
    void clean() {
        jdbc.execute("TRUNCATE daily_log, client, extra_field RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO client (client_id, name, birth_date, staff_id) VALUES (1,'가상 이용자','2000-01-01',1)");
    }

    static void expectError(Runnable action, HttpStatus status, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    assertThat(((ApiException) e).getStatus()).isEqualTo(status);
                    assertThat(((ApiException) e).getCode()).isEqualTo(code);
                });
    }

    static SaveDiaryRequest diary(Map<String, String> extras, String updatedAt) {
        return new SaveDiaryRequest("1", "2026-11-07", "completed", "맑음", null, "양호", null, List.of(), "", extras, updatedAt);
    }

    @Test
    void 팀장은_추가하고_이름을_바꾸고_숨길_수_있다() {
        ExtraField meal = fields.add(LEAD, new ExtraFieldRequest(" 식사량 ", null));
        ExtraField note = fields.add(LEAD, new ExtraFieldRequest("보호자 전달사항", null));
        assertThat(meal.label()).isEqualTo("식사량");
        assertThat(meal.active()).isTrue();
        assertThat(note.order()).isGreaterThan(meal.order());     // 맨 뒤에 들어간다

        assertThat(fields.update(LEAD, meal.id(), new ExtraFieldRequest("식사 상태", null)).label()).isEqualTo("식사 상태");
        assertThat(fields.update(LEAD, meal.id(), new ExtraFieldRequest(null, false)).active()).isFalse();
        assertThat(fields.list()).extracting(ExtraField::label).containsExactly("식사 상태", "보호자 전달사항");
    }

    @Test
    void 담당자는_바꿀_수_없다() {
        expectError(() -> fields.add(STAFF, new ExtraFieldRequest("식사량", null)), HttpStatus.FORBIDDEN, "FORBIDDEN");
        ExtraField meal = fields.add(LEAD, new ExtraFieldRequest("식사량", null));
        expectError(() -> fields.update(STAFF, meal.id(), new ExtraFieldRequest(null, false)), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    void 이름_검사() {
        fields.add(LEAD, new ExtraFieldRequest("식사량", null));
        // 띄어쓰기만 다른 이름, 기본 항목 이름은 겹친다
        expectError(() -> fields.add(LEAD, new ExtraFieldRequest("식사 량", null)), HttpStatus.CONFLICT, "DUPLICATE_EXTRA_FIELD");
        expectError(() -> fields.add(LEAD, new ExtraFieldRequest("특이 사항", null)), HttpStatus.CONFLICT, "DUPLICATE_EXTRA_FIELD");
        // 빈 이름, 긴 이름, 양식 표시 문법 글자
        expectError(() -> fields.add(LEAD, new ExtraFieldRequest("  ", null)), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        expectError(() -> fields.add(LEAD, new ExtraFieldRequest("가".repeat(21), null)), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        expectError(() -> fields.add(LEAD, new ExtraFieldRequest("{식사}", null)), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        // 자기 이름으로 다시 저장하는 건 괜찮다
        ExtraField meal = fields.list().get(0);
        assertThat(fields.update(LEAD, meal.id(), new ExtraFieldRequest("식사량", null)).label()).isEqualTo("식사량");
        expectError(() -> fields.update(LEAD, "999", new ExtraFieldRequest(null, false)), HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    @Test
    void 보이는_항목은_20개까지() {
        for (int i = 1; i <= ExtraFieldService.MAX_ACTIVE; i++) {
            fields.add(LEAD, new ExtraFieldRequest("항목" + i, null));
        }
        expectError(() -> fields.add(LEAD, new ExtraFieldRequest("하나더", null)), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        // 하나를 숨기면 다시 추가할 수 있고, 숨긴 걸 다시 보이게 하려면 자리가 있어야 한다
        String first = fields.list().get(0).id();
        fields.update(LEAD, first, new ExtraFieldRequest(null, false));
        fields.add(LEAD, new ExtraFieldRequest("하나더", null));
        expectError(() -> fields.update(LEAD, first, new ExtraFieldRequest(null, true)), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    @Test
    void 일지에_저장하고_다시_읽는다() {
        String meal = fields.add(LEAD, new ExtraFieldRequest("식사량", null)).id();
        String note = fields.add(LEAD, new ExtraFieldRequest("보호자 전달사항", null)).id();

        Map<String, String> extras = new HashMap<>();
        extras.put(meal, "  절반 정도 \n남김 ");
        extras.put(note, "   ");                                   // 빈 값은 저장하지 않는다
        DiaryResponse saved = tx.execute(s -> diaries.create(diary(extras, null), STAFF));
        assertThat(saved.extraFields()).containsExactly(Map.entry(meal, "절반 정도 \n남김"));

        // 통째로 교체: 보내지 않은 항목의 값은 지워진다
        DiaryResponse updated = tx.execute(s -> diaries.update(saved.id(), diary(Map.of(note, "약 챙기기"), saved.updatedAt()), STAFF));
        assertThat(updated.extraFields()).containsExactly(Map.entry(note, "약 챙기기"));
        assertThat(updated.lastEditorId()).isEqualTo(String.valueOf(STAFF));

        // 항목을 숨겨도 지난 일지의 값은 남고, 숨긴 항목 값으로 다시 저장할 수도 있다
        fields.update(LEAD, note, new ExtraFieldRequest(null, false));
        assertThat(diaries.get(saved.id()).extraFields()).containsEntry(note, "약 챙기기");
        DiaryResponse again = tx.execute(s -> diaries.update(saved.id(), diary(Map.of(note, "약 챙기기 (오후)"), updated.updatedAt()), LEAD));
        assertThat(again.extraFields()).containsExactly(Map.entry(note, "약 챙기기 (오후)"));
    }

    @Test
    void 없는_항목_번호나_긴_값은_거절() {
        expectError(() -> tx.execute(s -> diaries.create(diary(Map.of("999", "값"), null), STAFF)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        expectError(() -> tx.execute(s -> diaries.create(diary(Map.of("abc", "값"), null), STAFF)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        String meal = fields.add(LEAD, new ExtraFieldRequest("식사량", null)).id();
        expectError(() -> tx.execute(s -> diaries.create(diary(Map.of(meal, "가".repeat(2001)), null), STAFF)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        // 값이 없으면 항목이 하나도 없어도 저장된다 (기존 화면 호환)
        assertThat(tx.execute(s -> diaries.create(diary(null, null), STAFF)).extraFields()).isEmpty();
    }
}

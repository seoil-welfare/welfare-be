package kr.seoil.welfare.extrafield;

import java.sql.Types;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 추가 항목 SQL 모음 (extra_field) */
@Repository
public class ExtraFieldRepository {

    private static final String COLUMNS = "field_id, name, sort_order, is_active";

    private final NamedParameterJdbcTemplate jdbc;

    public ExtraFieldRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 숨긴 항목까지 전부, 화면 순서대로 */
    public List<ExtraField> list() {
        return jdbc.query("SELECT " + COLUMNS + " FROM extra_field ORDER BY sort_order, field_id",
                new MapSqlParameterSource(), (rs, n) -> new ExtraField(String.valueOf(rs.getLong("field_id")),
                        rs.getString("name"), rs.getInt("sort_order"), rs.getBoolean("is_active")));
    }

    public Optional<ExtraField> find(long id) {
        return list().stream().filter(f -> f.id().equals(String.valueOf(id))).findFirst();
    }

    /** 맨 뒤에 추가 → 새 번호 */
    public long insert(String label) {
        Long id = jdbc.queryForObject("INSERT INTO extra_field (name, sort_order)"
                        + " VALUES (:name, (SELECT coalesce(max(sort_order), 0) + 1 FROM extra_field)) RETURNING field_id",
                new MapSqlParameterSource("name", label), Long.class);
        return id;
    }

    /** 이름·사용 여부 바꾸기. null인 칸은 그대로 둔다 */
    public void update(long id, String label, Boolean active) {
        jdbc.update("UPDATE extra_field SET name = coalesce(:name, name), is_active = coalesce(:active, is_active),"
                        + " updated_at = now() WHERE field_id = :id",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("name", label, Types.VARCHAR)
                        .addValue("active", active, Types.BOOLEAN));
    }
}

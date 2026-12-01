package kr.seoil.welfare.extrafield;

import java.util.List;

import kr.seoil.welfare.auth.SessionStaff;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

/**
 *  GET  /api/extra-fields        추가 항목 전부 (숨긴 것 포함, 직원 누구나)
 *  POST /api/extra-fields        { "label": "식사량" } 추가 (팀장·국장만)
 *  PUT  /api/extra-fields/{id}   { "label": ... } 이름 변경 / { "active": false } 숨기기 (팀장·국장만)
 * 규칙은 ExtraFieldService에 있다.
 */
@RestController
@RequestMapping("/api/extra-fields")
public class ExtraFieldController {

    private final ExtraFieldService service;

    public ExtraFieldController(ExtraFieldService service) {
        this.service = service;
    }

    @GetMapping
    public List<ExtraField> list(@SessionAttribute(name = SessionStaff.KEY, required = false) Long staffId) {
        SessionStaff.require(staffId);
        return service.list();
    }

    @PostMapping
    public ResponseEntity<ExtraField> add(
            @SessionAttribute(name = SessionStaff.KEY, required = false) Long staffId,
            @RequestBody ExtraFieldRequest body) {
        long actor = SessionStaff.require(staffId);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.add(actor, body));
    }

    @PutMapping("/{id}")
    public ExtraField update(
            @SessionAttribute(name = SessionStaff.KEY, required = false) Long staffId,
            @PathVariable String id,
            @RequestBody ExtraFieldRequest body) {
        long actor = SessionStaff.require(staffId);
        return service.update(actor, id, body);
    }
}

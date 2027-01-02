package vip.mate.base.authz;

import org.junit.jupiter.api.Test;
import vip.mate.base.exception.BizException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObjectSubjectRefTest {

    @Test
    void parsesValidObjectRefs() {
        ObjectRef ref = ObjectRef.parse("project:proj-1001");
        assertEquals("project", ref.type());
        assertEquals("proj-1001", ref.id());
        assertEquals("project:proj-1001", ref.format());
    }

    @Test
    void rejectsInvalidObjectRefs() {
        assertThrows(BizException.class, () -> ObjectRef.parse("Project:1"));
        assertThrows(BizException.class, () -> ObjectRef.parse("project:"));
        assertThrows(BizException.class, () -> ObjectRef.parse(":123"));
        assertThrows(BizException.class, () -> ObjectRef.of("project", "1' OR '1'='1"));
    }

    @Test
    void parsesDirectUsersetAndWildcardSubjects() {
        SubjectRef direct = SubjectRef.parse("user:42");
        assertEquals("", direct.relation());
        assertFalse(direct.isUserset());
        assertFalse(direct.isWildcard());
        assertEquals("user:42", direct.format());

        SubjectRef userset = SubjectRef.parse("dept:10#member");
        assertTrue(userset.isUserset());
        assertEquals("member", userset.relation());
        assertEquals("dept:10#member", userset.format());

        SubjectRef wildcard = SubjectRef.parse("user:*");
        assertTrue(wildcard.isWildcard());
        assertEquals("user:*", wildcard.format());

        assertThrows(BizException.class, () -> SubjectRef.parse("user:*#member"));
        assertThrows(BizException.class, () -> SubjectRef.parse("dept:10#"));
    }
}

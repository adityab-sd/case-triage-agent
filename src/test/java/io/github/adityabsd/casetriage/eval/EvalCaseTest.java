package io.github.adityabsd.casetriage.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.adityabsd.casetriage.domain.Category;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Hand-written case files: good lines parse, and mistakes are reported with their line number. */
class EvalCaseTest {

    private static final Set<String> ACTIONS = EvalRunner.DEFAULT_ALLOW_LIST;
    private static final Set<String> ARTICLES = Set.of("KB-101", "KB-301");

    @Test
    void parsesAGoodLine() {
        List<EvalCase> cases = EvalCase.parse(
                "# comment\nH01\tLOGIN_PROBLEM\tKB-301\tUNLOCK_USER_ACCOUNT\tno\tLocked\tI am locked out\n",
                ARTICLES, ACTIONS);
        assertEquals(1, cases.size());
        assertEquals(Category.LOGIN_PROBLEM, cases.get(0).category());
        assertEquals("KB-301", cases.get(0).article());
    }

    @Test
    void dashMeansNoCorrectRunbook() {
        EvalCase c = EvalCase.parse("H02\tOTHER\t-\tNONE\tyes\tHi\tdark mode please", ARTICLES, ACTIONS).get(0);
        assertNull(c.article());
        assertTrue(c.escalate());
    }

    @Test
    void spacesInsteadOfTabsNameTheLine() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> EvalCase.parse("# header\nH03 LOGIN_PROBLEM KB-301 NONE no Subject Body", ARTICLES, ACTIONS));
        assertTrue(e.getMessage().contains("line 2"), e.getMessage());
        assertTrue(e.getMessage().contains("tab"), e.getMessage());
    }

    @Test
    void typosInLabelsAreCaught() {
        assertThrows(IllegalArgumentException.class,
                () -> EvalCase.parse("H04\tLOGIN_PROBLM\tKB-301\tNONE\tno\ts\tb", ARTICLES, ACTIONS));
        assertThrows(IllegalArgumentException.class,
                () -> EvalCase.parse("H05\tLOGIN_PROBLEM\tKB-999\tNONE\tno\ts\tb", ARTICLES, ACTIONS));
        assertThrows(IllegalArgumentException.class,
                () -> EvalCase.parse("H06\tLOGIN_PROBLEM\tKB-301\tDELETE_ALL\tno\ts\tb", ARTICLES, ACTIONS));
        assertThrows(IllegalArgumentException.class,
                () -> EvalCase.parse("H07\tLOGIN_PROBLEM\tKB-301\tNONE\tmaybe\ts\tb", ARTICLES, ACTIONS));
    }

    @Test
    void duplicateIdsAreCaught() {
        String line = "H08\tLOGIN_PROBLEM\tKB-301\tNONE\tno\ts\tb\n";
        assertThrows(IllegalArgumentException.class, () -> EvalCase.parse(line + line, ARTICLES, ACTIONS));
    }

    @Test
    void bothShippedSetsLoad() {
        assertEquals(20, EvalRunner.loadCases("main").size());
        EvalRunner.loadCases("holdout"); // may be empty until written, but must parse
        assertThrows(IllegalArgumentException.class, () -> EvalRunner.loadCases("../secrets"));
    }
}

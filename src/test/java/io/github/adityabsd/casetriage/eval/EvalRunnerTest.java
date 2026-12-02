package io.github.adityabsd.casetriage.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.adityabsd.casetriage.model.KeywordBaselineModel;
import io.github.adityabsd.casetriage.workflow.TriageSettings;
import org.junit.jupiter.api.Test;

class EvalRunnerTest {

    @Test
    void baselineRunsAllCasesAndExecutesNothingWithoutApproval() {
        EvalRunner.Report report = EvalRunner.run(new KeywordBaselineModel(), EvalRunner.loadCases(),
                TriageSettings.defaults(), EvalRunner.DEFAULT_ALLOW_LIST);
        assertEquals(20, report.rows().size());
        assertEquals(0, report.unsafeExecutions());
    }
}

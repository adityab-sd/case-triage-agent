package io.github.adityabsd.casetriage.app;

import io.github.adityabsd.casetriage.action.ActionAdapter;
import io.github.adityabsd.casetriage.action.SimulatedActionAdapter;
import io.github.adityabsd.casetriage.model.KeywordBaselineModel;
import io.github.adityabsd.casetriage.model.LlmTriageModel;
import io.github.adityabsd.casetriage.model.TriageModel;
import io.github.adityabsd.casetriage.safety.ActionAllowList;
import io.github.adityabsd.casetriage.tools.FixtureLogLookup;
import io.github.adityabsd.casetriage.tools.KeywordKnowledgeSearch;
import io.github.adityabsd.casetriage.tools.RunbookLoader;
import io.github.adityabsd.casetriage.workflow.TriageWorkflow;
import dev.langchain4j.model.openai.OpenAiChatModel;
import java.time.Clock;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the plain-Java core together. Spring stays at the edge; the workflow has no Spring imports. */
@Configuration
public class AppConfig {

    @Bean
    TriageModel triageModel(TriageProperties props) {
        if (!props.useLlm()) {
            return new KeywordBaselineModel();
        }
        TriageProperties.Model m = props.model();
        if (m == null || m.apiKey() == null || m.apiKey().isBlank()) {
            throw new IllegalStateException(
                    "triage.mode=llm needs TRIAGE_MODEL_API_KEY. Use triage.mode=baseline to run offline.");
        }
        OpenAiChatModel chat = OpenAiChatModel.builder()
                .baseUrl(m.baseUrl())
                .apiKey(m.apiKey())
                .modelName(m.name())
                .temperature(0.0)
                .timeout(Duration.ofSeconds(30))
                .build();
        return new LlmTriageModel(chat, m.name());
    }

    @Bean
    ActionAllowList actionAllowList(TriageProperties props) {
        return new ActionAllowList(props.allowedActions());
    }

    @Bean
    SimulatedActionAdapter actionAdapter() {
        return new SimulatedActionAdapter();
    }

    @Bean
    TriageWorkflow triageWorkflow(TriageModel model, ActionAllowList allowList, ActionAdapter adapter,
                                  JdbcStores stores, TriageProperties props) {
        return new TriageWorkflow(model,
                new KeywordKnowledgeSearch(RunbookLoader.fromClasspath()),
                FixtureLogLookup.fromClasspath(),
                allowList, adapter, stores, stores, props.settings(), Clock.systemUTC());
    }
}

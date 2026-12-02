package io.github.adityabsd.casetriage.app;

import io.github.adityabsd.casetriage.eval.Demo;
import io.github.adityabsd.casetriage.eval.EvalRunner;
import io.github.adityabsd.casetriage.model.TriageModel;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** "--eval" prints the metrics table for the configured model. "--demo" walks one case end to end. */
@Component
public class CliRunner implements ApplicationRunner {

    private final TriageModel model;
    private final TriageProperties props;

    public CliRunner(TriageModel model, TriageProperties props) {
        this.model = model;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (args.containsOption("eval")) {
            System.out.println(EvalRunner.run(model, EvalRunner.loadCases(), props.settings(),
                    props.allowedActions()).toTable());
        } else if (args.containsOption("demo")) {
            Demo.run(model, props.settings(), props.allowedActions(), System.out);
        }
    }
}

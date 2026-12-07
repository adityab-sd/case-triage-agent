package io.github.adityabsd.casetriage.app;

import io.github.adityabsd.casetriage.eval.Demo;
import io.github.adityabsd.casetriage.eval.EvalRunner;
import io.github.adityabsd.casetriage.model.TriageModel;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** "--eval" prints the metrics table (add "--set=holdout" for the held-out cases). "--demo" walks one case end to end. */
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
            String set = args.containsOption("set") ? args.getOptionValues("set").get(0) : "main";
            var cases = EvalRunner.loadCases(set);
            if (cases.isEmpty()) {
                System.out.println("No cases in the '" + set + "' set yet.");
                return;
            }
            System.out.println("Case set: " + set);
            System.out.println(EvalRunner.run(model, cases, props.settings(), props.allowedActions()).toTable());
        } else if (args.containsOption("demo")) {
            Demo.run(model, props.settings(), props.allowedActions(), System.out);
        }
    }
}

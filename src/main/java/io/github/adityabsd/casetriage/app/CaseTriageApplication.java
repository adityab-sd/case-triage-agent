package io.github.adityabsd.casetriage.app;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Starts the service. With "--demo" or "--eval" it runs once on the command line and exits;
 * otherwise it serves the REST API.
 */
@SpringBootApplication
@EnableConfigurationProperties(TriageProperties.class)
public class CaseTriageApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(CaseTriageApplication.class);
        if (Arrays.stream(args).anyMatch(a -> a.equals("--demo") || a.equals("--eval"))) {
            app.setWebApplicationType(WebApplicationType.NONE);
        }
        app.run(args);
    }
}

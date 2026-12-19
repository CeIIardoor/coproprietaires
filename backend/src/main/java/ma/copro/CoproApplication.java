package ma.copro;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CoproApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoproApplication.class, args);
    }
}

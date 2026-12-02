package dev.teamboard;

import dev.teamboard.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class TeamboardApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(TeamboardApiApplication.class, args);
	}

}

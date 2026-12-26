package vip.mate.agent;

import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * MateCloud standalone Agent microservice entry point (port 9070).
 *
 * @author mateaix
 */
@SpringBootApplication(scanBasePackages = "vip.mate.agent")
@EnableDiscoveryClient
@EnableDubbo
@EnableAsync
public class MateAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(MateAgentApplication.class, args);
    }
}

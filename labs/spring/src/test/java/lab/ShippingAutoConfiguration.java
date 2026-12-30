package lab;

import org.springframework.boot.autoconfigure.*;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.*;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(name = "com.fasterxml.jackson.databind.ObjectMapper")
@ConditionalOnProperty(prefix = "shipping", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ShippingAutoConfiguration.Options.class)
public class ShippingAutoConfiguration {
    @ConfigurationProperties("shipping")
    public record Options(String region, int fee) {}
    public record Quote(String region, int fee) {}

    @Bean
    @ConditionalOnMissingBean
    Quote defaultQuote(Options options) {
        return new Quote(options.region(), options.fee());
    }
}

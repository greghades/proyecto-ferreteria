package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.ferreteriavm.api.config.DemoDataSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class DemoDataSeederDisabledIntegrationTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void demoDataSeederBeanIsNotRegisteredWhenDisabled() {
        assertThat(context.getBeanNamesForType(DemoDataSeeder.class)).isEmpty();
    }
}

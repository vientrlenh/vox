package com.sep.vox.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AliasFor;

import com.sep.vox.config.GraphQLTestSecurityConfiguration;
import com.sep.vox.interfaces.graphql.scalar.DateScalarsGraphQLConfig;
import com.sep.vox.interfaces.graphql.exception.GlobalExceptionResolver;
import com.sep.vox.interfaces.shared.locale.Messages;

/**
 * A GraphQL slice for one controller: the real schema from {@code src/main/resources/graphql}, the real
 * {@code GlobalExceptionResolver}, the {@code DateTime}/{@code Date} scalar wiring and {@code @PreAuthorize}, with use cases supplied as
 * {@code @MockitoBean}. No database and no Docker, so it runs in {@code test}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@GraphQlTest
@Import({ GraphQLTestSecurityConfiguration.class, GlobalExceptionResolver.class, DateScalarsGraphQLConfig.class,
    Messages.class, GraphQLControllerTest.RealMessageSourceConfiguration.class })
public @interface GraphQLControllerTest {

    @AliasFor(annotation = GraphQlTest.class, attribute = "controllers")
    Class<?>[] value();

    @TestConfiguration(proxyBeanMethods = false)
    class RealMessageSourceConfiguration {

        @Bean
        MessageSource messageSource() {
            return MessageTestSupport.realBundles();
        }
    }
}

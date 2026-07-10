package com.playground.commerce.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/** Activates {@code @CreatedDate} / {@code @LastModifiedDate} population on {@code BaseEntity}. */
@Configuration
@EnableJpaAuditing
public class JpaConfig {}

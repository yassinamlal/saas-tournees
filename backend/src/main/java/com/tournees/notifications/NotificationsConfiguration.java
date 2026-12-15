package com.tournees.notifications;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration(proxyBeanMethods = false)
class NotificationsConfiguration {

    /**
     * Serveur de mails indisponible : le message est retenté 6 fois, toutes les 10 s, avant
     * d'être abandonné (et journalisé). Les autres messages de la partition attendent.
     */
    @Bean
    CommonErrorHandler gestionErreursKafka() {
        return new DefaultErrorHandler(new FixedBackOff(10_000L, 6));
    }
}

package com.autofolio.config;

import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.AsyncAnnotationBeanPostProcessor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Habilita @Async com executor limitado (ADR-001 §4). Com {@code spring.threads.virtual.enabled},
 * o executor padrão do Spring Boot seria ilimitado (uma thread virtual por tarefa, sem fila),
 * então o {@code applicationTaskExecutor} é definido aqui como pool de threads: tamanho, fila e
 * keep-alive vêm de {@code spring.task.execution.*} (application.yml) e o TaskDecorator abaixo
 * propaga o MDC. A política de rejeição (o Boot não tem propriedade para ela) é descartar a
 * tarefa com log WARN: rodar na thread da requisição bloquearia o HTTP no SMTP e deixaria o
 * tempo de resposta do forgot-password depender de o e-mail existir.
 */
@Slf4j
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * Executor das tarefas {@code @Async}: pool limitado com fila; o builder aplica as
     * propriedades {@code spring.task.execution.*} e o TaskDecorator. O alias
     * {@code taskExecutor} é o nome que o {@code @Async} procura quando há mais de um
     * TaskExecutor no contexto (o {@code taskScheduler} do {@code @EnableScheduling} é outro);
     * sem ele o {@code @Async} cairia num SimpleAsyncTaskExecutor ilimitado, sem MDC nem
     * rejeição. Pelo alias, qualquer {@code @Async} futuro já usa este pool.
     */
    @Bean(name = {TaskExecutionAutoConfiguration.APPLICATION_TASK_EXECUTOR_BEAN_NAME,
            AsyncAnnotationBeanPostProcessor.DEFAULT_TASK_EXECUTOR_BEAN_NAME})
    public ThreadPoolTaskExecutor applicationTaskExecutor(ThreadPoolTaskExecutorBuilder builder) {
        var executor = builder.build();
        executor.setRejectedExecutionHandler((task, pool) -> log.warn(
                "Tarefa assíncrona descartada: executor saturado (ativas={}, fila={}, "
                + "capacidadeMaxima={})", pool.getActiveCount(), pool.getQueue().size(),
                pool.getMaximumPoolSize()));
        return executor;
    }

    /**
     * Propaga o MDC (requestId) da thread da requisição para a tarefa assíncrona e o limpa ao fim.
     */
    @Bean
    public TaskDecorator mdcTaskDecorator() {
        return task -> {
            Map<String, String> context = MDC.getCopyOfContextMap();
            return () -> {
                var previous = MDC.getCopyOfContextMap();
                if (context != null) {
                    MDC.setContextMap(context);
                } else {
                    MDC.clear();
                }
                try {
                    task.run();
                } finally {
                    if (previous != null) {
                        MDC.setContextMap(previous);
                    } else {
                        MDC.clear();
                    }
                }
            };
        };
    }
}

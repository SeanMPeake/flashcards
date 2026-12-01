package com.flashcards.analytics.messaging;

import com.flashcards.common.events.StudyEvents;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// RabbitMQ setup for Analytics: its own queue, subscribed to the study.events
// exchange. It receives its own copy of every study event, independently of Review
// Insights; neither consumer knows the other exists, and the deck service knows
// neither.
//
// Declaring is idempotent: RabbitMQ creates each item if missing and leaves it alone
// otherwise, so the services can start in any order.
@Configuration
public class MessagingConfig {

    public static final String QUEUE = "analytics.study-progress";

    // Where messages go when they can never be processed (see StudyProgressListener).
    public static final String DEAD_LETTER_QUEUE = QUEUE + ".dlq";

    @Bean
    public FanoutExchange studyEventsExchange() {
        return new FanoutExchange(StudyEvents.EXCHANGE, true, false);
    }

    // Durable: the queue, and the messages waiting in it, survive a broker restart.
    // A rejected message is moved to the dead-letter queue through RabbitMQ's default
    // exchange (""), which routes by queue name.
    @Bean
    public Queue studyProgressQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding studyProgressBinding() {
        return BindingBuilder.bind(studyProgressQueue()).to(studyEventsExchange());
    }
}

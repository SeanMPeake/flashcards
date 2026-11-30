package com.flashcards.insights.messaging;

import com.flashcards.common.events.StudyEvents;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// RabbitMQ setup for the consuming side: this service's own queue, subscribed to
// the study.events exchange (the "sub" in pub/sub). The deck service doesn't know
// this queue exists; any other consumer (Analytics) binds a queue of its own and
// gets its own copy of every event.
//
// Declaring is idempotent: RabbitMQ creates each item if missing and leaves it alone
// otherwise, so the services can start in any order. Both sides declare the exchange.
@Configuration
public class MessagingConfig {

    public static final String QUEUE = "review-insights.study-progress";

    // Where messages go when they can't be processed (see StudyProgressListener).
    public static final String DEAD_LETTER_QUEUE = QUEUE + ".dlq";

    @Bean
    public FanoutExchange studyEventsExchange() {
        return new FanoutExchange(StudyEvents.EXCHANGE, true, false);
    }

    // Durable: the queue, and the messages waiting in it, survive a broker restart,
    // so events published while this service is down are processed when it is back.
    // A rejected message is moved to the dead-letter queue: the "" exchange is
    // RabbitMQ's default exchange, which routes by queue name.
    @Bean
    public Queue studyProgressQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(DEAD_LETTER_QUEUE)
                .build();
    }

    // Parked messages wait here, visible on the dashboard, until someone looks at them.
    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding studyProgressBinding() {
        return BindingBuilder.bind(studyProgressQueue()).to(studyEventsExchange());
    }
}

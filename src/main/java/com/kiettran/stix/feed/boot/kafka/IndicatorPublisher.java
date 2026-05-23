package com.kiettran.stix.feed.boot.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kiettran.stix.feed.boot.config.AppProperties;
import com.kiettran.stix.feed.boot.domain.Indicator;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publishes indicator JSON to Kafka via Spring's {@link KafkaTemplate}.
 *
 * <p>The producer itself is auto-configured by {@code spring-kafka} from
 * {@code application.yml}: bootstrap servers, idempotence, acknowledgment
 * mode, timeouts, and serializers all live there. This class is the
 * application-level wrapper that adds the per-record headers
 * ({@code content-type}, {@code stix-version}, {@code trace-id}) and
 * exposes a synchronous {@link #publish} method matching the contract
 * controllers expect.
 *
 * <p>The framework-free counterpart wraps the plain {@code kafka-clients}
 * {@code KafkaProducer} and constructs its config in code, around 80
 * lines including {@link Properties} setup and shutdown wiring. The shape
 * of the {@code publish} method is identical between the two; the
 * difference is whether producer configuration is YAML-driven or
 * code-driven.
 *
 * <p>{@code KafkaTemplate.send()} returns {@code
 * CompletableFuture<SendResult<K,V>>}, so the {@link RecordMetadata} that
 * the controller layer expects is unwrapped from the {@code SendResult}
 * after the future resolves. The {@code healthy} flag flips on success
 * and failure so the {@code /ready} endpoint can report current Kafka
 * state without an extra probe.
 */
@Component
public class IndicatorPublisher {

    private static final Logger log = LoggerFactory.getLogger(IndicatorPublisher.class);

    private final KafkaTemplate<String, byte[]> template;
    private final ObjectMapper objectMapper;
    private final String topic;
    private volatile boolean healthy = true;

    public IndicatorPublisher(KafkaTemplate<String, byte[]> template,
                              ObjectMapper objectMapper,
                              AppProperties props) {
        this.template = template;
        this.objectMapper = objectMapper;
        this.topic = props.kafka().topic();
    }

    public RecordMetadata publish(Indicator indicator, String traceId) {
        try {
            byte[] value = objectMapper.writeValueAsBytes(indicator);
            ProducerRecord<String, byte[]> rec = new ProducerRecord<>(topic, null, indicator.id(), value);
            rec.headers().add(new RecordHeader("content-type", "application/json".getBytes(StandardCharsets.UTF_8)));
            rec.headers().add(new RecordHeader("stix-version", "2.1".getBytes(StandardCharsets.UTF_8)));
            if (traceId != null) {
                rec.headers().add(new RecordHeader("trace-id", traceId.getBytes(StandardCharsets.UTF_8)));
            }
            SendResult<String, byte[]> result = template.send(rec).get(11, TimeUnit.SECONDS);
            RecordMetadata md = result.getRecordMetadata();
            healthy = true;
            return md;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            healthy = false;
            throw new PublishException("Kafka publish interrupted", e);
        } catch (ExecutionException | TimeoutException | JsonProcessingException e) {
            healthy = false;
            log.warn("Kafka publish failed for id={}: {}", indicator.id(), e.toString());
            throw new PublishException("Kafka publish failed: " + e.getMessage(), e);
        }
    }

    public boolean isHealthy() { return healthy; }

    public static final class PublishException extends RuntimeException {
        public PublishException(String msg, Throwable cause) { super(msg, cause); }
    }
}

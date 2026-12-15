package ma.emsi.ecosense.observation.controller;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;

class ObservationEventTest extends AbstractApiTest {

	private static final String JENA_SENSOR_ID = "20000000-0000-0000-0000-000000000001";

	@Test
	void publishesOneEventPerBatchKeyedBySensor() {
		try (KafkaConsumer<String, String> consumer = consumer()) {
			consumer.subscribe(List.of("observation.ingested"));
			consumer.poll(Duration.ofMillis(500));

			given()
					.contentType(ContentType.JSON)
					.body(Map.of("sensorCode", "JENA-01", "timestamp", "2009-01-01T05:00:00Z", "values",
							List.of(Map.of("variableCode", "T", "value", -8.05),
									Map.of("variableCode", "p", "value", 996.5))))
			.when()
					.post("/api/observations")
			.then()
					.statusCode(201);

			List<ConsumerRecord<String, String>> received = poll(consumer, Duration.ofSeconds(15));
			assertThat(received).hasSize(1);
			ConsumerRecord<String, String> record = received.get(0);
			assertThat(record.key()).isEqualTo(JENA_SENSOR_ID);

			JsonPath json = new JsonPath(record.value());
			assertThat(UUID.fromString(json.getString("eventId"))).isNotNull();
			assertThat(json.getString("occurredAt")).isNotBlank();
			assertThat(json.getString("sensorId")).isEqualTo(JENA_SENSOR_ID);
			assertThat(json.getString("stationCode")).isEqualTo("JENA");
			assertThat(json.getString("timestamp")).isEqualTo("2009-01-01T05:00:00Z");
			assertThat(json.getList("values.variableCode")).containsExactlyInAnyOrder("T", "p");
			assertThat(json.getString("values.find { it.variableCode == 'T' }.quality")).isEqualTo("VALID");
			assertThat(json.getDouble("values.find { it.variableCode == 'T' }.value")).isEqualTo(-8.05);
		}
	}

	private static KafkaConsumer<String, String> consumer() {
		Map<String, Object> props = new HashMap<>();
		props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
		props.put(ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
		props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
		return new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer());
	}

	private static List<ConsumerRecord<String, String>> poll(KafkaConsumer<String, String> consumer, Duration timeout) {
		List<ConsumerRecord<String, String>> all = new ArrayList<>();
		long deadline = System.nanoTime() + timeout.toNanos();
		while (System.nanoTime() < deadline) {
			ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
			records.forEach(r -> {
				if (JENA_SENSOR_ID.equals(r.key()) && r.value().contains("2009-01-01T05:00:00Z")) {
					all.add(r);
				}
			});
			if (!all.isEmpty() && records.isEmpty()) {
				break;
			}
		}
		return all;
	}

}

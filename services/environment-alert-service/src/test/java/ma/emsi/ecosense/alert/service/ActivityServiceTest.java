package ma.emsi.ecosense.alert.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import io.micrometer.tracing.Tracer;
import ma.emsi.ecosense.alert.dto.ActivityEvent;
import ma.emsi.ecosense.alert.dto.ActivityEvent.Type;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent.MeasurementValue;

class ActivityServiceTest {

	private final ActivityService service = new ActivityService(
			new StaticListableBeanFactory().getBeanProvider(Tracer.class),
			"observation.ingested", "prediction.created", "alert.raised");

	@Test
	void keepsTheLastTwoHundredNewestFirst() {
		List<UUID> ids = IntStream.range(0, 205).mapToObj(i -> UUID.randomUUID()).toList();
		ids.forEach(id -> service.recordObservation(observation(id)));

		List<ActivityEvent> recent = service.recent(500);

		assertThat(recent).hasSize(ActivityService.CAPACITY);
		assertThat(recent.getFirst().eventId()).isEqualTo(ids.getLast());
		assertThat(recent.getLast().eventId()).isEqualTo(ids.get(5));
		assertThat(service.recent(20)).extracting(ActivityEvent::eventId)
				.containsExactlyElementsOf(ids.reversed().subList(0, 20));
	}

	@Test
	void observationEventCarriesStationAndValueCount() {
		UUID id = UUID.randomUUID();
		service.recordObservation(observation(id));

		ActivityEvent event = service.recent(1).getFirst();

		assertThat(event.type()).isEqualTo(Type.OBSERVATION);
		assertThat(event.topic()).isEqualTo("observation.ingested");
		assertThat(event.stationCode()).isEqualTo("JENA");
		assertThat(event.valueCount()).isEqualTo(2);
		assertThat(event.traceId()).isNull();
	}

	private static ObservationIngestedEvent observation(UUID eventId) {
		return new ObservationIngestedEvent(eventId, Instant.now(), UUID.randomUUID(), "JENA",
				Instant.parse("2026-12-01T10:00:00Z"),
				List.of(new MeasurementValue("T", 21.4, "VALID"), new MeasurementValue("p", 990.1, "VALID")));
	}

}

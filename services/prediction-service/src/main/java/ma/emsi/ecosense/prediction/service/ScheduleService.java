package ma.emsi.ecosense.prediction.service;

import java.util.List;
import java.util.UUID;

import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ma.emsi.ecosense.prediction.dto.ScheduleDto;
import ma.emsi.ecosense.prediction.entity.PredictionSchedule;
import ma.emsi.ecosense.prediction.exception.ResourceNotFoundException;
import ma.emsi.ecosense.prediction.mapper.ScheduleMapper;
import ma.emsi.ecosense.prediction.repository.PredictionRequestRepository;
import ma.emsi.ecosense.prediction.repository.PredictionScheduleRepository;

@Service
public class ScheduleService {

	private final PredictionScheduleRepository scheduleRepository;
	private final PredictionRequestRepository requestRepository;
	private final ScheduleMapper mapper;
	private final PredictionScheduler scheduler;
	private final TransactionTemplate tx;

	public ScheduleService(PredictionScheduleRepository scheduleRepository,
			PredictionRequestRepository requestRepository, ScheduleMapper mapper, PredictionScheduler scheduler,
			TransactionTemplate tx) {
		this.scheduleRepository = scheduleRepository;
		this.requestRepository = requestRepository;
		this.mapper = mapper;
		this.scheduler = scheduler;
		this.tx = tx;
	}

	public List<ScheduleDto> findAll() {
		return scheduleRepository.findAll().stream().map(mapper::toDto).toList();
	}

	public ScheduleDto create(ScheduleDto dto, String user) {
		if (!CronExpression.isValidExpression(dto.cronExpression())) {
			throw new IllegalArgumentException("cronExpression: expression cron invalide");
		}
		PredictionSchedule schedule = mapper.toEntity(dto);
		schedule.setCreatedBy(user);
		schedule = scheduleRepository.save(schedule);
		scheduler.refresh();
		return mapper.toDto(schedule);
	}

	public void delete(UUID id) {
		tx.executeWithoutResult(status -> {
			if (!scheduleRepository.existsById(id)) {
				throw new ResourceNotFoundException("Schedule", id);
			}
			// Past requests keep their SCHEDULED trigger but lose the link to the removed schedule.
			requestRepository.detachSchedule(id);
			scheduleRepository.deleteById(id);
		});
		scheduler.refresh();
	}

}

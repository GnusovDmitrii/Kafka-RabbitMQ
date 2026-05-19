package ru.netology.claimsservice.service;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import ru.netology.claimsservice.dto.CreditClaim;
import ru.netology.claimsservice.entity.ClaimEntity;
import ru.netology.brokerevents.events.ClaimEvent;
import ru.netology.brokerevents.events.DecisionEvent;
import ru.netology.claimsservice.model.ClaimStatus;
import ru.netology.claimsservice.repository.ClaimsRepository;

import java.util.List;
import java.util.Optional;

@Service
public class ClaimsService {
    private ClaimsRepository claimsRepository;

    @Value("${spring.kafka.template.default-topic}")
    private String kafkaTopicName;

    private final KafkaTemplate<String, ClaimEvent> kafkaTemplate;

    @Autowired
    public ClaimsService(ClaimsRepository claimsRepository, KafkaTemplate<String, ClaimEvent> kafkaTemplate) {
        this.claimsRepository = claimsRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    public Long processClaim(CreditClaim claim) {
        ClaimEntity entity = new ClaimEntity(claim);
        claimsRepository.saveAndFlush(entity);

        ClaimEvent event = new ClaimEvent();
        event.setId(entity.getId());
        event.setAmount(entity.getAmount());
        event.setTerm(entity.getTerm());
        event.setIncome(entity.getIncome());
        event.setCurrentCreditLoad(entity.getCurrentCreditLoad());
        event.setCurrentCreditRating(entity.getCurrentCreditRating());

        kafkaTemplate.send(kafkaTopicName, event);
        return entity.getId();
    }

    @RabbitListener(queues = "${spring.rabbitmq.queue.name}")
    public void processClaimDecision(DecisionEvent event) {
        Long id = event.getId();
        ClaimStatus status = event.getDecision() ? ClaimStatus.APPROVED : ClaimStatus.REJECTED;
        Optional<ClaimEntity> optEntity = claimsRepository.findById(id);
        if (optEntity.isPresent()) {
            ClaimEntity entity = optEntity.get();
            entity.setStatus(status);
            claimsRepository.saveAndFlush(entity);
        }
    }

    public Optional<ClaimEntity> getClaimById(Long id) {
        return claimsRepository.findById(id);
    }

    public List<ClaimEntity> getAllClaims() {
        List<ClaimEntity> entityList = claimsRepository.findAll();
        return entityList;
    }
}
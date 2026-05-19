package ru.netology.decisionservice.service;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import ru.netology.brokerevents.events.ClaimEvent;
import ru.netology.brokerevents.events.DecisionEvent;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class CreditCalcService {
    private final RabbitTemplate rabbitTemplate;

    @Value("${spring.rabbitmq.queue.name}")
    private String messageQueue;

    public CreditCalcService(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @KafkaListener(topics = "${spring.kafka.template.default-topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void processCreditClaim(ClaimEvent event) {
        // Аннуитетный платёж (18% годовых)
        double annualRate = 0.18;
        double monthlyRate = annualRate / 12;
        int months = event.getTerm();
        double amount = event.getAmount().doubleValue();
        double monthlyPaymentDouble = amount * (monthlyRate * Math.pow(1 + monthlyRate, months))
                / (Math.pow(1 + monthlyRate, months) - 1);
        BigDecimal monthlyPayment = BigDecimal.valueOf(monthlyPaymentDouble).setScale(2, RoundingMode.HALF_UP);

        // Общая нагрузка
        BigDecimal totalMonthlyPayment = monthlyPayment.add(event.getCurrentCreditLoad());

        // Проверка условия (исправлено: <= 50%)
        BigDecimal halfIncome = event.getIncome().multiply(BigDecimal.valueOf(0.5));
        boolean approved = totalMonthlyPayment.compareTo(halfIncome) <= 0;

        DecisionEvent dEvent = new DecisionEvent(event.getId(), approved);
        rabbitTemplate.convertAndSend(messageQueue, dEvent);
    }
}
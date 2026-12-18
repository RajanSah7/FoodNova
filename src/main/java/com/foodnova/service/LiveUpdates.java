package com.foodnova.service;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * STOMP pushes, sent only after the transaction commits so a screen never shows
 * an order that was rolled back.
 *   /topic/track/{trackCode}  - the customer's own device
 *   /topic/kitchen/{canteenId} - kitchen and counter screens (refresh signal)
 */
@Service
public class LiveUpdates {
    private final SimpMessagingTemplate broker;

    public LiveUpdates(SimpMessagingTemplate broker) {
        this.broker = broker;
    }

    public void order(String trackCode, Object view) {
        afterCommit(() -> broker.convertAndSend("/topic/track/" + trackCode, view));
    }

    public void kitchen(Long canteenId, String reason) {
        afterCommit(() -> broker.convertAndSend("/topic/kitchen/" + canteenId, java.util.Map.of("reason", reason)));
    }

    private void afterCommit(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { r.run(); }
            });
        } else {
            r.run();
        }
    }
}

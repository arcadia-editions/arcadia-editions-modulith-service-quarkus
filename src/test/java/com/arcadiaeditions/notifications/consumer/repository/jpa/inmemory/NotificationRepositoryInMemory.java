package com.arcadiaeditions.notifications.consumer.repository.jpa.inmemory;

import com.arcadiaeditions.notifications.consumer.domain.*;
import com.arcadiaeditions.notifications.consumer.repository.jpa.NotificationRepository;

public class NotificationRepositoryInMemory extends InMemoryJpaRepository<Notification, Long>
        implements NotificationRepository {

    private long sequence = 1;

    @Override
    protected Long idOf(Notification entity) {
        return entity.getId();
    }

    @Override
    protected void setId(Notification entity, Long id) {
        entity.setId(id);
    }

    @Override
    protected Long newId() {
        long next = sequence++;

        return next;
    }
}

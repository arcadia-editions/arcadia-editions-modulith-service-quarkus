package com.arcadiaeditions.notifications.consumer.config;

import com.arcadiaeditions.notifications.consumer.repository.jpa.*;
import com.arcadiaeditions.notifications.consumer.repository.jpa.inmemory.*;

public class RepositoriesInMemoryConfig {

    protected final NotificationRepositoryInMemory notificationRepository = new NotificationRepositoryInMemory();

    public NotificationRepositoryInMemory notificationRepository() {
        return notificationRepository;
    }
}

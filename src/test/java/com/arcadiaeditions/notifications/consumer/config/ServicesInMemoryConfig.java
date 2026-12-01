package com.arcadiaeditions.notifications.consumer.config;

import com.arcadiaeditions.config.TestDataLoader;
import com.arcadiaeditions.notifications.consumer.domain.*;
import com.arcadiaeditions.notifications.consumer.events.*;
import com.arcadiaeditions.notifications.consumer.service.*;
import com.arcadiaeditions.notifications.consumer.service.impl.*;
import com.arcadiaeditions.notifications.consumer.service.impl.mappers.*;
import java.time.Clock;
import java.util.List;
import org.mapstruct.factory.Mappers;

/**
 * In-memory services. Constructed the same way the CDI beans are, without a container.
 */
public class ServicesInMemoryConfig extends RepositoriesInMemoryConfig {

    private final Clock clock = com.arcadiaeditions.common.TestClock.fixed();

    public Clock clock() {
        return clock;
    }

    private final InMemoryEventPublisher eventPublisher = new InMemoryEventPublisher();
    private final NotificationSender notificationSender =
            new com.arcadiaeditions.notifications.consumer.sender.StandInNotificationSender();
    protected final NotificationsConsumerService notificationsConsumerService = new NotificationsConsumerServiceImpl(
            notificationRepository(),
            Mappers.getMapper(NotificationsConsumerServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class),
            notificationSender,
            clock);

    public NotificationSender notificationSender() {
        return notificationSender;
    }

    public NotificationsConsumerService notificationsConsumerService() {
        return notificationsConsumerService;
    }

    static List<Notification> _notifications;

    public void reloadTestData() {

        var testDataLoader = new TestDataLoader(List.of(Notification.class));
        var notifications = _notifications != null
                ? _notifications
                : testDataLoader.loadCollectionTestDataAsObjects(Notification.class);
        notificationRepository().deleteAll();
        notificationRepository().saveAll(notifications);
        eventPublisher.getEvents().clear();
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}

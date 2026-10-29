package org.backend.notification.inapp.realtime;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Đẩy event tới trình duyệt sau khi transaction commit (cùng ý InAppNotificationPublisher của Flexin): FE không bao
 * giờ nhận id mà API danh sách chưa trả được.
 */
@Component
@RequiredArgsConstructor
public class NotificationRealtimePublisher {

    private final NotificationStreamRegistry registry;
    private final ObjectProvider<RedisNotificationRelay> relay;

    public void publishAfterCommit(Long userId, String event, Object data) {
        NotificationStreamMessage message = new NotificationStreamMessage(userId, event, data);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(message);
                }
            });
        } else {
            publish(message);
        }
    }

    /** Bật fan-out thì đi qua Redis (instance này cũng nhận lại); Redis lỗi thì ít nhất gửi cho kết nối tại chỗ. */
    private void publish(NotificationStreamMessage message) {
        RedisNotificationRelay redis = relay.getIfAvailable();
        if (redis == null || !redis.publish(message)) {
            registry.send(message);
        }
    }
}

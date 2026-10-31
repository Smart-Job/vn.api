package org.backend.support.realtime;

import org.backend.support.config.SupportEnabled;
import org.backend.support.model.SupportModels.Conversation;
import org.backend.support.model.SupportTypes.Mode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/** Transport-independent commit notification. No message content, credentials or profile data. */
@Component
@SupportEnabled
public class SupportChangePublisher {
    private static final Logger LOG = LoggerFactory.getLogger(SupportChangePublisher.class);
    public enum Type { CONVERSATION_CHANGED, READ_STATE_CHANGED }

    /** Routing fields requesterId/readerId/readerMode are internal and never sent to the browser. */
    public record CommittedChange(UUID eventId, Type type, long conversationId, long requesterId,
                                  Long readerId, Mode readerMode, long stateVersion,
                                  long lastMessageSeq, long lastEventSeq, Long assignedAdminId,
                                  boolean assignedAdminEligible, boolean messageCreated) {
        public CommittedChange(UUID eventId, Type type, long conversationId, long requesterId,
                               Long readerId, Mode readerMode, long stateVersion,
                               long lastMessageSeq, long lastEventSeq) {
            this(eventId, type, conversationId, requesterId, readerId, readerMode,
                    stateVersion, lastMessageSeq, lastEventSeq, null, false, false);
        }
    }

    private final ApplicationEventPublisher events;

    public SupportChangePublisher(ApplicationEventPublisher events) {
        this.events = events;
    }

    public void conversationChanged(Conversation conversation, boolean assignedAdminEligible, boolean messageCreated) {
        afterCommit(new CommittedChange(UUID.randomUUID(), Type.CONVERSATION_CHANGED, conversation.getId(),
                conversation.getRequesterId(), null, null, conversation.getStateVersion(),
                conversation.getLastMessageSeq(), conversation.getLastEventSeq(),
                conversation.getAssignedAdminId(), assignedAdminEligible, messageCreated));
    }

    public void readStateChanged(Conversation conversation, long reader, Mode mode) {
        afterCommit(new CommittedChange(UUID.randomUUID(), Type.READ_STATE_CHANGED, conversation.getId(),
                conversation.getRequesterId(), reader, mode, conversation.getStateVersion(),
                conversation.getLastMessageSeq(), conversation.getLastEventSeq()));
    }

    private void afterCommit(CommittedChange change) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Support changes must be published inside their database transaction");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    events.publishEvent(change);
                } catch (RuntimeException failure) {
                    // The write is already committed. Notification failure must not turn it into a false REST failure.
                    LOG.warn("Support notification unavailable after commit; clients must resync through REST");
                }
            }
        });
    }
}

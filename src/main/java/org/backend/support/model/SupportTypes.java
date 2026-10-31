package org.backend.support.model;

public final class SupportTypes {
    private SupportTypes() { }
    public enum Mode { REQUESTER, ADMIN }
    public enum Status { OPEN, IN_PROGRESS, RESOLVED }
    public enum Category { ACCOUNT, COMPANY_VERIFICATION, JOB_POST, APPLICATION, RESUME, OTHER }
    public enum EventType { CREATED, CLAIMED, RELEASED, ASSIGNED, RESOLVED, REOPENED }
    public enum Action { CREATE, SEND, REOPEN, CLAIM, RELEASE, ASSIGN, RESOLVE }
    public enum View { ALL, OPEN, MINE, NEEDS_REASSIGNMENT, RESOLVED }
    public enum StatusGroup { ALL, ACTIVE, RESOLVED }
}

package org.backend.interview.videosdk;

import java.util.List;

public final class VideoSdkConstant {
    public static final String SIGNATURE_HEADER = "videosdk-signature";

    public static final String WEBHOOK_SESSION_STARTED = "session-started";
    public static final String WEBHOOK_SESSION_ENDED = "session-ended";
    public static final String WEBHOOK_PARTICIPANT_JOINED = "participant-joined";
    public static final String WEBHOOK_PARTICIPANT_LEFT = "participant-left";
    public static final List<String> WEBHOOK_EVENTS = List.of(WEBHOOK_SESSION_STARTED, WEBHOOK_SESSION_ENDED,
            WEBHOOK_PARTICIPANT_JOINED, WEBHOOK_PARTICIPANT_LEFT);

    public static final String AUTO_CLOSE_TYPE = "session-end-and-deactivate";

    public static final String PERMISSION_ALLOW_JOIN = "allow_join";
    /** Token gọi REST API của VideoSDK, không vào phòng được. */
    public static final String ROLE_CRAWLER = "crawler";
    /** Token vào phòng, không gọi được REST API. */
    public static final String ROLE_RTC = "rtc";
    /** Thiếu version 2 thì roomId / participantId / roles trong token bị bỏ qua. */
    public static final int TOKEN_VERSION = 2;
    public static final long SERVER_TOKEN_TTL_SECONDS = 600;

    public static final int SESSIONS_PAGE_SIZE = 50;

    private VideoSdkConstant() {
    }
}

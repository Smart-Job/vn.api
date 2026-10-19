package org.backend.interview.videosdk;

public class VideoSdkException extends RuntimeException {

    public VideoSdkException(String message) {
        super(message);
    }

    public VideoSdkException(String message, Throwable cause) {
        super(message, cause);
    }
}

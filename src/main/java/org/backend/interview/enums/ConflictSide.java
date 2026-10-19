package org.backend.interview.enums;

public enum ConflictSide {
    /** Buổi của chính NTD đang thao tác (kể cả buổi khác của cùng ứng viên với NTD này). */
    EMPLOYER,
    /** Buổi của ứng viên. NTD xem thì chỉ thấy khung giờ khi buổi thuộc NTD khác. */
    CANDIDATE
}

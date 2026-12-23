package com.company.portal.entity;

public enum MessageEmailStatus {
    PENDING,
    SENT,
    FAILED,
    NOT_CONFIGURED,
    /** No recipient has an email address, so only the portal inbox was used. */
    NOT_NEEDED
}

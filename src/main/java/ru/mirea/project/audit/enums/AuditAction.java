package ru.mirea.project.audit.enums;

public enum AuditAction {
    LOGIN_SUCCESS,
    LOGIN_FAILURE,
    LOGOUT,

    CREATE,
    UPDATE,
    DELETE,

    ARCHIVE,
    RESTORE,
    STATUS_CHANGE,

    BULK_UPDATE,
    CSV_IMPORT,
    CSV_EXPORT,

    PASSWORD_CHANGE,
    PASSWORD_RESET,

    ROLE_CHANGE,
    ACCOUNT_ACTIVATE,
    ACCOUNT_DEACTIVATE
}
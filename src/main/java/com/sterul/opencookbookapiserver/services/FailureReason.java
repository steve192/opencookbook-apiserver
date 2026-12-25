package com.sterul.opencookbookapiserver.services;

import java.nio.file.FileSystemException;

import org.springframework.core.NestedExceptionUtils;

/** What went wrong, as an administrator should read it. */
public final class FailureReason {

    private FailureReason() {
    }

    /** The innermost cause names the actual problem, such as a refused connection or a rejected login. */
    public static String of(Throwable e) {
        var cause = NestedExceptionUtils.getMostSpecificCause(e);
        var message = cause.getMessage() == null ? "" : cause.getMessage();
        // The message of a file error is only the path.
        if (cause == e && !(e instanceof FileSystemException)) {
            return message.isBlank() ? e.getClass().getSimpleName() : message;
        }
        var name = cause.getClass().getSimpleName();
        return message.isBlank() ? name : name + ": " + message;
    }
}

package com.worthmeter.backend.sec;

public class SecDirectoryException extends RuntimeException {
    public SecDirectoryException(String message) {
        super(message);
    }

    public SecDirectoryException(String message, Throwable cause) {
        super(message, cause);
    }
}

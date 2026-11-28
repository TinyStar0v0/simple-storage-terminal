package com.simpleterminal.util;

public final class Log {

    private static final String PREFIX = "[simpleterminal] ";

    public void info(String message) {
        System.out.println(PREFIX + message);
    }

    public void warn(String message) {
        System.out.println(PREFIX + "WARN " + message);
    }

    public void error(String message, Throwable t) {
        System.out.println(PREFIX + "ERROR " + message);
        if (t != null) t.printStackTrace(System.out);
    }
}

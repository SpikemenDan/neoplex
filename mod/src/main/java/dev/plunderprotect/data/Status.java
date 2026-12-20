package dev.plunderprotect.data;

public enum Status {
    PROTECTED, PLUNDERER;

    public static Status parse(String s, Status fallback) {
        try {
            return valueOf(s.trim().toUpperCase());
        } catch (Exception e) {
            return fallback;
        }
    }

    public String pretty() {
        return this == PROTECTED ? "Protected" : "Plunderer";
    }
}

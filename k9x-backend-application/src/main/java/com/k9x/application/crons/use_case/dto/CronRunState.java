package com.k9x.application.crons.use_case.dto;

public enum CronRunState {
    RUNNING("running"),
    DONE("done"),
    FAILED("failed");

    private final String param;

    CronRunState(String param) {
        this.param = param;
    }

    /**
     * The name the admin endpoint answers with.
     */
    public String param() {
        return param;
    }
}

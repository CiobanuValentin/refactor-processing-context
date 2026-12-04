package com.bnp.pf.transformation.scalproxy.exception;

import lombok.Getter;

// Neschimbat.
@Getter
public class ScalApiException extends RuntimeException {
    private final Integer statusCode;
    private final String problemDetail;

    public ScalApiException(Integer statusCode, String problemDetail, Throwable cause) {
        super(problemDetail, cause);
        this.problemDetail = problemDetail;
        this.statusCode = statusCode;
    }
}

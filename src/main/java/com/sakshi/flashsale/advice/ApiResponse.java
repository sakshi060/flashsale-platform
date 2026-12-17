package com.sakshi.flashsale.advice;

import lombok.Data;

import java.time.Instant;

@Data
public class ApiResponse<T> {

    private Instant timeStamp;
    private T data;
    private ApiError error;

    private ApiResponse() {
        this.timeStamp = Instant.now();
    }

    public static <T> ApiResponse<T> success(T data) {
        ApiResponse<T> response = new ApiResponse<>();
        response.data = data;
        return response;
    }

    public static <T> ApiResponse<T> failure(ApiError error) {
        ApiResponse<T> response = new ApiResponse<>();
        response.error = error;
        return response;
    }
}

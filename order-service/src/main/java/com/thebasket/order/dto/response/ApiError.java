package com.thebasket.order.dto.response;

import java.time.Instant;

//  Common error shape returned for every failed request.
public record ApiError(Instant timestamp, int status, String code, String message, String path, String correlationId) {
}
package com.thebasket.order.dto.response;

import java.util.List;

// One page of orders. page starts at 0.
public record OrderPageResponse(List<OrderResponse> content, int page, int size, long totalElements, int totalPages) {
}

package com.realworld.financeback;

import java.util.List;

public record CashStatusResponse(
        List<CashStatusItemResponse> notes
) {
}

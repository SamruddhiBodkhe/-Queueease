package com.queueease.service;

import com.queueease.dto.Views;
import com.queueease.security.UserPrincipal;
import com.queueease.web.error.ApiException;
import org.springframework.stereotype.Service;

@Service
public class StaffDesk {

    private final TokenFlowService tokens;

    public StaffDesk(TokenFlowService tokens) {
        this.tokens = tokens;
    }

    public Views.Token callNext(long counterId, UserPrincipal principal) {
        ApiException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return tokens.callNext(counterId, principal);
            } catch (ApiException ex) {
                if (!"TOKEN_CHANGED".equals(ex.getCode())) {
                    throw ex;
                }
                last = ex;
            }
        }
        throw last == null
                ? Errors.conflict("QUEUE_EMPTY", "Nobody is waiting for this counter")
                : last;
    }
}

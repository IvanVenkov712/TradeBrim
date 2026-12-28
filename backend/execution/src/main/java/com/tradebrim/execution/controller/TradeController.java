package com.tradebrim.execution.controller;

import com.tradebrim.execution.dto.TradeDto;
import com.tradebrim.execution.dto.TradeFilter;
import com.tradebrim.execution.service.TradeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/trades")
@RequiredArgsConstructor
public class TradeController {
    private final TradeService tradeService;

    @GetMapping
    @PreAuthorize("hasRole('TRADER')")
    public Page<TradeDto> search(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @ModelAttribute TradeFilter filter,
        @PageableDefault(
            size = 20,
            sort = "createdAt",
            direction = Sort.Direction.DESC
        ) Pageable pageable
    ) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Page offset exceeds the maximum supported value"
            );
        }
        Sort sort = pageable.getSort();
        if (sort.getOrderFor("id") == null) {
            pageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                sort.and(Sort.by(Sort.Direction.ASC, "id"))
            );
        }

        UUID userId = UUID.fromString(jwt.getSubject());
        return tradeService.search(userId, filter, pageable);
    }

    @GetMapping("/{tradeId}")
    @PreAuthorize("hasRole('TRADER')")
    public ResponseEntity<TradeDto> getOrder(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID tradeId
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(
            tradeService.getById(userId, tradeId)
        );
    }
}

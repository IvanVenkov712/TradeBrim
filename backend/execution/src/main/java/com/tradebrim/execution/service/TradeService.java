package com.tradebrim.execution.service;

import com.tradebrim.execution.domain.Trade;
import com.tradebrim.execution.dto.TradeDto;
import com.tradebrim.execution.dto.TradeFilter;
import com.tradebrim.execution.exception.TradeNotFoundException;
import com.tradebrim.execution.repository.TradeRepository;
import com.tradebrim.execution.repository.specification.TradeSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TradeService {
    private final TradeRepository tradeRepository;

    @Transactional(readOnly = true)
    public Page<TradeDto> search(
        UUID userId,
        TradeFilter filter,
        Pageable pageable
    ) {
        return tradeRepository.findAll(
                TradeSpecifications.filter(userId, filter), pageable)
            .map(TradeDto::of);
    }

    @Transactional(readOnly = true)
    public TradeDto getById(UUID userId, UUID tradeId) {
        Trade trade = tradeRepository.findById(tradeId).orElseThrow(
            () -> new TradeNotFoundException("Trade was not found")
        );
        if (!trade.getOrder().getUserId().equals(userId)) {
            throw new TradeNotFoundException("Trade was not found");
        }
        return TradeDto.of(trade);
    }
}

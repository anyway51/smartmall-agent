package com.smartmall.payment.outbox;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Mapper
public interface PaymentOutboxMapper {

    int insert(PaymentOutboxEvent event);

    List<Long> findEligibleIds(
            @Param("now") LocalDateTime now,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("limit") int limit);

    int claim(
            @Param("id") long id,
            @Param("workerId") String workerId,
            @Param("now") LocalDateTime now,
            @Param("staleBefore") LocalDateTime staleBefore);

    Optional<PaymentOutboxEvent> findById(@Param("id") long id);

    int markSent(
            @Param("id") long id,
            @Param("workerId") String workerId,
            @Param("sentAt") LocalDateTime sentAt);

    int markRetry(
            @Param("id") long id,
            @Param("workerId") String workerId,
            @Param("status") String status,
            @Param("attempts") int attempts,
            @Param("nextAttemptAt") LocalDateTime nextAttemptAt,
            @Param("lastError") String lastError,
            @Param("updatedAt") LocalDateTime updatedAt);
}

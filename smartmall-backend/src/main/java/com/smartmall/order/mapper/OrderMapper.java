package com.smartmall.order.mapper;

import com.smartmall.order.model.CustomerOrder;
import com.smartmall.order.model.OrderItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface OrderMapper {

    int insertOrder(CustomerOrder order);

    int insertItem(OrderItem item);

    int insertInventoryLog(@Param("skuId") long skuId, @Param("orderId") long orderId,
                           @Param("changeQuantity") int changeQuantity,
                           @Param("quantityBefore") int quantityBefore,
                           @Param("quantityAfter") int quantityAfter,
                           @Param("changeType") String changeType);

    int insertStatusLog(@Param("orderId") long orderId, @Param("fromStatus") String fromStatus,
                        @Param("toStatus") String toStatus, @Param("reason") String reason);

    List<CustomerOrder> findByUserId(@Param("userId") long userId);

    Optional<CustomerOrder> findByIdAndUserId(@Param("id") long id, @Param("userId") long userId);

    Optional<CustomerOrder> findById(@Param("id") long id);

    Optional<CustomerOrder> findByUserIdAndIdempotencyKey(
            @Param("userId") long userId,
            @Param("idempotencyKey") String idempotencyKey);

    List<OrderItem> findItemsByOrderId(@Param("orderId") long orderId);

    int markPaidIfPending(@Param("id") long id);
}

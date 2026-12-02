package org.backend.payment.service;

import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.payment.dto.response.CompanySubscriptionResponse;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.repository.CompanySubscriptionRepository;
import org.backend.payment.repository.PaymentGatewayLogRepository;
import org.backend.payment.repository.PaymentOrderRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCompanyNameLookupTest {
    @Mock private PaymentOrderRepository orders;
    @Mock private PaymentGatewayLogRepository gatewayLogs;
    @Mock private CompanySubscriptionRepository subscriptions;
    @Mock private CompanyRepository companies;
    @Mock private AdminAccessPolicy access;
    @InjectMocks private AdminPaymentService payments;
    @InjectMocks private AdminPaymentOrderService paymentOrders;
    @InjectMocks private AdminSubscriptionService adminSubscriptions;

    @Test
    void searchOrdersKeepsCompanyWithoutName() {
        when(orders.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                PaymentOrder.builder().id(1L).companyId(10L).build(),
                PaymentOrder.builder().id(2L).companyId(20L).build())));
        when(companies.findAllById(anyList())).thenReturn(List.of(
                Company.builder().id(10L).build(), Company.builder().id(20L).name("Acme").build()));

        List<PaymentOrderResponse> items = payments.searchOrders(null).getItems();

        assertEquals(2, items.size());
        assertEquals(10L, items.get(0).getCompanyId());
        assertNull(items.get(0).getCompanyName());
        assertEquals("Acme", items.get(1).getCompanyName());
    }

    @Test
    void getOrderKeepsCompanyWithoutName() {
        when(orders.findByCode("ORDER-1")).thenReturn(Optional.of(
                PaymentOrder.builder().id(1L).code("ORDER-1").companyId(10L).build()));
        when(companies.findAllById(anyList())).thenReturn(List.of(Company.builder().id(10L).build()));
        when(gatewayLogs.findByOrderCodeOrderByCreatedAtAscIdAsc("ORDER-1")).thenReturn(List.of());

        PaymentOrderResponse response = paymentOrders.getOrder("ORDER-1");

        assertEquals(10L, response.getCompanyId());
        assertNull(response.getCompanyName());
    }

    @Test
    void searchSubscriptionsKeepsCompanyWithoutName() {
        when(subscriptions.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                CompanySubscription.builder().id(1L).companyId(10L).build(),
                CompanySubscription.builder().id(2L).companyId(20L).build())));
        when(companies.findAllById(anyList())).thenReturn(List.of(
                Company.builder().id(10L).build(), Company.builder().id(20L).name("Acme").build()));

        List<CompanySubscriptionResponse> items = adminSubscriptions.search(null).getItems();

        assertEquals(2, items.size());
        assertEquals(10L, items.get(0).getCompanyId());
        assertNull(items.get(0).getCompanyName());
        assertEquals("Acme", items.get(1).getCompanyName());
    }
}

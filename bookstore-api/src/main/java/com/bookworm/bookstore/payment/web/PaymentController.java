package com.bookworm.bookstore.payment.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.bookworm.bookstore.payment.dto.CompletePaymentRequest;
import com.bookworm.bookstore.payment.dto.InitiatePaymentRequest;
import com.bookworm.bookstore.payment.dto.PaymentResponse;
import com.bookworm.bookstore.payment.service.PaymentService;
import com.bookworm.bookstore.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class PaymentController {

    private final PaymentService paymentService;
    private final CurrentUser currentUser;

    public PaymentController(PaymentService paymentService, CurrentUser currentUser) {
        this.paymentService = paymentService;
        this.currentUser = currentUser;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<PaymentResponse> initiate(@Valid @RequestBody InitiatePaymentRequest request) {
        PaymentResponse payment = paymentService.initiate(currentUser.requireUserId(), request.orderId(),
                request.method());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(payment.id()).toUri();
        return ResponseEntity.created(location).body(payment);
    }

    @GetMapping("/payments/{paymentId}")
    public PaymentResponse get(@PathVariable Long paymentId) {
        return paymentService.get(currentUser.requireUserId(), paymentId);
    }

    @PostMapping("/payments/{paymentId}/complete")
    public PaymentResponse complete(@PathVariable Long paymentId,
                                    @Valid @RequestBody(required = false) CompletePaymentRequest request) {
        return paymentService.complete(currentUser.requireUserId(), paymentId, request);
    }

    @GetMapping("/orders/{orderId}/payments")
    public List<PaymentResponse> listForOrder(@PathVariable Long orderId) {
        return paymentService.listForOrder(currentUser.requireUserId(), orderId);
    }
}

package com.bookworm.bookstore.shipping.web;

import com.bookworm.bookstore.shipping.dto.ShippingQuoteRequest;
import com.bookworm.bookstore.shipping.dto.ShippingQuoteResponse;
import com.bookworm.bookstore.shipping.service.ShippingQuoteService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/shipping")
public class ShippingController {

    private final ShippingQuoteService quoteService;

    public ShippingController(ShippingQuoteService quoteService) {
        this.quoteService = quoteService;
    }

    @PostMapping("/quote")
    public ShippingQuoteResponse quote(@Valid @RequestBody ShippingQuoteRequest request) {
        return quoteService.quote(request);
    }

    @GetMapping("/estimate")
    public ShippingQuoteResponse estimate(@RequestParam Long bookId,
                                          @RequestParam @Pattern(regexp = "^[1-9][0-9]{5}$",
                                                  message = "must be a 6-digit Indian PIN code") String pincode) {
        return quoteService.estimate(bookId, pincode);
    }
}

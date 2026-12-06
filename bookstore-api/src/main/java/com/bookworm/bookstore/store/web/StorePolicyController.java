package com.bookworm.bookstore.store.web;

import com.bookworm.bookstore.store.dto.StorePolicyResponse;
import com.bookworm.bookstore.store.service.StoreQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public policy of the default store. */
@RestController
@RequestMapping("/api/v1/store")
public class StorePolicyController {

    private final StoreQueryService storeQueryService;

    public StorePolicyController(StoreQueryService storeQueryService) {
        this.storeQueryService = storeQueryService;
    }

    @GetMapping("/policy")
    public StorePolicyResponse policy() {
        return storeQueryService.defaultPolicy();
    }
}

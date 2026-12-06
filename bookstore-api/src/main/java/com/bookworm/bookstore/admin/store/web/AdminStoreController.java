package com.bookworm.bookstore.admin.store.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.bookworm.bookstore.admin.store.service.AdminStoreService;
import com.bookworm.bookstore.store.dto.StorePolicyRequest;
import com.bookworm.bookstore.store.dto.StorePolicyResponse;
import com.bookworm.bookstore.store.dto.StoreRequest;
import com.bookworm.bookstore.store.dto.StoreResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/stores")
public class AdminStoreController {

    private final AdminStoreService service;

    public AdminStoreController(AdminStoreService service) {
        this.service = service;
    }

    @GetMapping
    public List<StoreResponse> list() {
        return service.listStores();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<StoreResponse> create(@Valid @RequestBody StoreRequest request) {
        StoreResponse created = service.createStore(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri()).body(created);
    }

    @GetMapping("/{storeId}")
    public StoreResponse get(@PathVariable Long storeId) {
        return service.getStore(storeId);
    }

    @PutMapping("/{storeId}")
    public StoreResponse update(@PathVariable Long storeId, @Valid @RequestBody StoreRequest request) {
        return service.updateStore(storeId, request);
    }

    @GetMapping("/{storeId}/policy")
    public StorePolicyResponse getPolicy(@PathVariable Long storeId) {
        return service.getPolicy(storeId);
    }

    @PutMapping("/{storeId}/policy")
    public StorePolicyResponse updatePolicy(@PathVariable Long storeId, @Valid @RequestBody StorePolicyRequest request) {
        return service.updatePolicy(storeId, request);
    }
}

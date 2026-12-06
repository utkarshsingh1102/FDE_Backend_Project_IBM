package com.bookworm.bookstore.store.service;

import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.store.domain.Store;
import com.bookworm.bookstore.store.dto.StorePolicyResponse;
import com.bookworm.bookstore.store.repository.StorePolicyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the store module: the default store's policy (public) and any store's policy (admin). */
@Service
public class StoreQueryService {

    private final PolicyProvider policyProvider;
    private final StorePolicyRepository policyRepository;

    public StoreQueryService(PolicyProvider policyProvider, StorePolicyRepository policyRepository) {
        this.policyProvider = policyProvider;
        this.policyRepository = policyRepository;
    }

    @Transactional(readOnly = true)
    public StorePolicyResponse defaultPolicy() {
        Store store = policyProvider.defaultStore();
        return policyOf(store.getId());
    }

    @Transactional(readOnly = true)
    public StorePolicyResponse policyOf(Long storeId) {
        return policyRepository.findByStoreId(storeId)
                .map(StorePolicyResponse::from)
                .orElseThrow(() -> new NotFoundException("Policy of store " + storeId + " not found"));
    }
}

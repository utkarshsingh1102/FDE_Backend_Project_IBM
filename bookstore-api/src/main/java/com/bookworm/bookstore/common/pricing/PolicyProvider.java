package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.store.domain.Store;
import com.bookworm.bookstore.store.repository.StorePolicyRepository;
import com.bookworm.bookstore.store.repository.StoreRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Policy of the default store ({@code stores.is_default = true}); the storefront always uses it. */
@Component
public class PolicyProvider {

    private final StoreRepository storeRepository;
    private final StorePolicyRepository storePolicyRepository;

    public PolicyProvider(StoreRepository storeRepository, StorePolicyRepository storePolicyRepository) {
        this.storeRepository = storeRepository;
        this.storePolicyRepository = storePolicyRepository;
    }

    /** @throws IllegalStateException when no default store / policy exists */
    @Transactional(readOnly = true)
    public StorePolicySnapshot current() {
        Store store = defaultStore();
        return storePolicyRepository.findByStoreId(store.getId())
                .map(StorePolicySnapshot::from)
                .orElseThrow(() -> new IllegalStateException("Default store " + store.getCode() + " has no policy"));
    }

    @Transactional(readOnly = true)
    public Store defaultStore() {
        return storeRepository.findByIsDefaultTrue()
                .orElseThrow(() -> new IllegalStateException("No default store configured"));
    }
}

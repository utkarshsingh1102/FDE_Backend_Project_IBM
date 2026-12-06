package com.bookworm.bookstore.admin.store.service;

import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.util.SlugUtil;
import com.bookworm.bookstore.store.domain.Catalog;
import com.bookworm.bookstore.store.domain.Store;
import com.bookworm.bookstore.store.domain.StorePolicy;
import com.bookworm.bookstore.store.dto.CatalogRequest;
import com.bookworm.bookstore.store.dto.CatalogResponse;
import com.bookworm.bookstore.store.dto.StorePolicyRequest;
import com.bookworm.bookstore.store.dto.StorePolicyResponse;
import com.bookworm.bookstore.store.dto.StoreRequest;
import com.bookworm.bookstore.store.dto.StoreResponse;
import com.bookworm.bookstore.store.repository.CatalogRepository;
import com.bookworm.bookstore.store.repository.StorePolicyRepository;
import com.bookworm.bookstore.store.repository.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Admin use cases for stores, store policies and catalogs (FR-80..82). */
@Service
public class AdminStoreService {

    private static final Logger log = LoggerFactory.getLogger(AdminStoreService.class);

    private final StoreRepository storeRepository;
    private final StorePolicyRepository policyRepository;
    private final CatalogRepository catalogRepository;
    private final AdminCatalogQuery query;

    public AdminStoreService(StoreRepository storeRepository, StorePolicyRepository policyRepository,
                             CatalogRepository catalogRepository, AdminCatalogQuery query) {
        this.storeRepository = storeRepository;
        this.policyRepository = policyRepository;
        this.catalogRepository = catalogRepository;
        this.query = query;
    }

    // ------------------------------------------------------------------ stores

    @Transactional(readOnly = true)
    public List<StoreResponse> listStores() {
        Map<Long, Long> counts = query.catalogCountsByStore();
        return storeRepository.findAllByOrderByIdAsc().stream()
                .map(s -> StoreResponse.from(s, counts.getOrDefault(s.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public StoreResponse getStore(Long storeId) {
        return toResponse(requireStore(storeId));
    }

    @Transactional
    public StoreResponse createStore(StoreRequest request) {
        if (storeRepository.existsByCode(request.code())) {
            throw new ConflictException(ErrorCode.SLUG_ALREADY_EXISTS, "Store code '" + request.code() + "' already exists");
        }
        Store store = new Store();
        apply(store, request);
        store = storeRepository.saveAndFlush(store);

        StorePolicy policy = new StorePolicy();
        policy.setStore(store);
        policyRepository.save(policy);

        if (Boolean.TRUE.equals(request.makeDefault())) {
            moveDefaultTo(store);
        }
        log.info("store created id={} code={}", store.getId(), store.getCode());
        return toResponse(store);
    }

    @Transactional
    public StoreResponse updateStore(Long storeId, StoreRequest request) {
        Store store = requireStore(storeId);
        storeRepository.findAllByOrderByIdAsc().stream()
                .filter(s -> s.getCode().equals(request.code()) && !s.getId().equals(storeId))
                .findAny()
                .ifPresent(s -> {
                    throw new ConflictException(ErrorCode.SLUG_ALREADY_EXISTS,
                            "Store code '" + request.code() + "' already exists");
                });
        apply(store, request);
        if (Boolean.TRUE.equals(request.makeDefault()) && !store.isDefault()) {
            moveDefaultTo(store);
        }
        // makeDefault=false on the current default is ignored: exactly one default store must remain.
        log.info("store updated id={} code={}", store.getId(), store.getCode());
        return toResponse(storeRepository.save(store));
    }

    private void apply(Store store, StoreRequest request) {
        store.setCode(request.code());
        store.setName(request.name().trim());
        store.setDescription(request.description());
        store.setActive(request.active() == null || request.active());
    }

    private void moveDefaultTo(Store target) {
        for (Store other : storeRepository.findAllByOrderByIdAsc()) {
            if (!other.getId().equals(target.getId()) && other.isDefault()) {
                other.setDefault(false);
            }
        }
        storeRepository.flush();
        target.setDefault(true);
        storeRepository.saveAndFlush(target);
    }

    // ------------------------------------------------------------------ policy

    @Transactional(readOnly = true)
    public StorePolicyResponse getPolicy(Long storeId) {
        requireStore(storeId);
        return StorePolicyResponse.from(requirePolicy(storeId));
    }

    @Transactional
    public StorePolicyResponse updatePolicy(Long storeId, StorePolicyRequest r) {
        Store store = requireStore(storeId);
        StorePolicy policy = policyRepository.findByStoreId(storeId).orElseGet(() -> {
            StorePolicy created = new StorePolicy();
            created.setStore(store);
            return created;
        });
        policy.setCancellationWindowHours(r.cancellationWindowHours());
        policy.setReturnWindowDays(r.returnWindowDays());
        policy.setFreeDeliveryThreshold(MoneyUtil.scale(r.freeDeliveryThreshold()));
        policy.setTaxRatePercent(MoneyUtil.scale(r.taxRatePercent()));
        policy.setLocalDeliveryCharge(MoneyUtil.scale(r.localDeliveryCharge()));
        policy.setRegionalDeliveryCharge(MoneyUtil.scale(r.regionalDeliveryCharge()));
        policy.setNationalDeliveryCharge(MoneyUtil.scale(r.nationalDeliveryCharge()));
        policy.setWarehousePincode(r.warehousePincode());
        policy.setPointsEarnPer100(r.pointsEarnPer100());
        policy.setPointValue(MoneyUtil.scale(r.pointValue()));
        policy.setMaxPointsRedeemPercent(r.maxPointsRedeemPercent());
        policy.setWelcomeBonusPoints(r.welcomeBonusPoints());
        policy.setMaxQtyPerItem(r.maxQtyPerItem());
        policy.setUpdatedAt(java.time.Instant.now());
        log.info("store policy updated storeId={}", storeId);
        return StorePolicyResponse.from(policyRepository.saveAndFlush(policy));
    }

    // ------------------------------------------------------------------ catalogs

    @Transactional(readOnly = true)
    public List<CatalogResponse> listCatalogs(Long storeId) {
        requireStore(storeId);
        Map<Long, Long> counts = query.bookCountsByCatalog(storeId);
        return catalogRepository.findByStoreIdOrderByIdAsc(storeId).stream()
                .map(c -> CatalogResponse.from(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional
    public CatalogResponse createCatalog(Long storeId, CatalogRequest request) {
        Store store = requireStore(storeId);
        String slug = slugFor(request);
        if (catalogRepository.existsBySlug(slug)) {
            throw new ConflictException(ErrorCode.SLUG_ALREADY_EXISTS, "Catalog slug '" + slug + "' already exists");
        }
        Catalog catalog = new Catalog();
        catalog.setStore(store);
        catalog.setSlug(slug);
        applyCatalog(catalog, request);
        catalog = catalogRepository.saveAndFlush(catalog);
        log.info("catalog created id={} storeId={}", catalog.getId(), storeId);
        return CatalogResponse.from(catalog, 0);
    }

    @Transactional
    public CatalogResponse updateCatalog(Long catalogId, CatalogRequest request) {
        Catalog catalog = requireCatalog(catalogId);
        if (request.slug() != null && !request.slug().isBlank() && !request.slug().equals(catalog.getSlug())) {
            if (catalogRepository.existsBySlug(request.slug())) {
                throw new ConflictException(ErrorCode.SLUG_ALREADY_EXISTS,
                        "Catalog slug '" + request.slug() + "' already exists");
            }
            catalog.setSlug(request.slug());
        }
        applyCatalog(catalog, request);
        catalog = catalogRepository.saveAndFlush(catalog);
        log.info("catalog updated id={}", catalogId);
        return CatalogResponse.from(catalog, query.countBooks(catalogId));
    }

    @Transactional
    public void deleteCatalog(Long catalogId) {
        Catalog catalog = requireCatalog(catalogId);
        if (query.countBooks(catalogId) > 0) {
            throw new ConflictException(ErrorCode.CATALOG_NOT_EMPTY,
                    "Catalog " + catalogId + " still contains books");
        }
        catalogRepository.delete(catalog);
        log.info("catalog deleted id={}", catalogId);
    }

    private static String slugFor(CatalogRequest request) {
        return request.slug() != null && !request.slug().isBlank() ? request.slug()
                : SlugUtil.slugify(request.name());
    }

    private static void applyCatalog(Catalog catalog, CatalogRequest request) {
        catalog.setName(request.name().trim());
        catalog.setDescription(request.description());
        catalog.setVisibility(request.visibility());
        catalog.setActive(request.active() == null || request.active());
    }

    // ------------------------------------------------------------------ helpers

    private StoreResponse toResponse(Store store) {
        return StoreResponse.from(store, query.catalogCountsByStore().getOrDefault(store.getId(), 0L));
    }

    private Store requireStore(Long storeId) {
        return storeRepository.findById(storeId).orElseThrow(() -> NotFoundException.of("Store", storeId));
    }

    private Catalog requireCatalog(Long catalogId) {
        return catalogRepository.findById(catalogId).orElseThrow(() -> NotFoundException.of("Catalog", catalogId));
    }

    private StorePolicy requirePolicy(Long storeId) {
        return policyRepository.findByStoreId(storeId)
                .orElseThrow(() -> new NotFoundException("Policy of store " + storeId + " not found"));
    }
}

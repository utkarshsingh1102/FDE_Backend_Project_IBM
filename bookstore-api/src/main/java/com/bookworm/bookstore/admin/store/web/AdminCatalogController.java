package com.bookworm.bookstore.admin.store.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.bookworm.bookstore.admin.store.service.AdminStoreService;
import com.bookworm.bookstore.store.dto.CatalogRequest;
import com.bookworm.bookstore.store.dto.CatalogResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/admin")
public class AdminCatalogController {

    private final AdminStoreService service;

    public AdminCatalogController(AdminStoreService service) {
        this.service = service;
    }

    @GetMapping("/stores/{storeId}/catalogs")
    public List<CatalogResponse> list(@PathVariable Long storeId) {
        return service.listCatalogs(storeId);
    }

    @PostMapping("/stores/{storeId}/catalogs")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<CatalogResponse> create(@PathVariable Long storeId,
                                                  @Valid @RequestBody CatalogRequest request) {
        CatalogResponse created = service.createCatalog(storeId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/admin/catalogs/{id}").buildAndExpand(created.id()).toUri()).body(created);
    }

    @PutMapping("/catalogs/{catalogId}")
    public CatalogResponse update(@PathVariable Long catalogId, @Valid @RequestBody CatalogRequest request) {
        return service.updateCatalog(catalogId, request);
    }

    @DeleteMapping("/catalogs/{catalogId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> delete(@PathVariable Long catalogId) {
        service.deleteCatalog(catalogId);
        return ResponseEntity.noContent().build();
    }
}

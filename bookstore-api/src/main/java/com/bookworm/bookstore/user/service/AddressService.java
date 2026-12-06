package com.bookworm.bookstore.user.service;

import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.user.domain.Address;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.dto.AddressRequest;
import com.bookworm.bookstore.user.dto.AddressResponse;
import com.bookworm.bookstore.user.repository.AddressRepository;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AddressService {

    private static final Logger log = LoggerFactory.getLogger(AddressService.class);

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final CurrentUser currentUser;

    public AddressService(AddressRepository addressRepository, UserRepository userRepository, CurrentUser currentUser) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list() {
        return addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(currentUser.requireUserId()).stream()
                .map(AddressResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AddressResponse get(Long addressId) {
        return AddressResponse.from(find(addressId));
    }

    @Transactional
    public AddressResponse create(AddressRequest request) {
        Long userId = currentUser.requireUserId();
        User user = userRepository.findById(userId).orElseThrow(() -> NotFoundException.of("User", userId));
        boolean first = addressRepository.countByUserId(userId) == 0;
        Address address = new Address();
        address.setUser(user);
        apply(address, request);
        boolean makeDefault = first || Boolean.TRUE.equals(request.makeDefault());
        if (makeDefault) {
            clearDefaults(userId, null);
        }
        address.setDefault(makeDefault);
        address = addressRepository.saveAndFlush(address);
        log.info("address created id={} userId={}", address.getId(), userId);
        return AddressResponse.from(address);
    }

    @Transactional
    public AddressResponse update(Long addressId, AddressRequest request) {
        Address address = find(addressId);
        apply(address, request);
        if (Boolean.TRUE.equals(request.makeDefault()) && !address.isDefault()) {
            clearDefaults(address.getUser().getId(), address.getId());
            address.setDefault(true);
        }
        return AddressResponse.from(addressRepository.saveAndFlush(address));
    }

    @Transactional
    public void delete(Long addressId) {
        Address address = find(addressId);
        Long userId = address.getUser().getId();
        boolean wasDefault = address.isDefault();
        addressRepository.delete(address);
        addressRepository.flush();
        if (wasDefault) {
            addressRepository.findFirstByUserIdOrderByCreatedAtDesc(userId).ifPresent(next -> {
                next.setDefault(true);
                addressRepository.saveAndFlush(next);
            });
        }
        log.info("address deleted id={} userId={}", addressId, userId);
    }

    @Transactional
    public AddressResponse setDefault(Long addressId) {
        Address address = find(addressId);
        if (!address.isDefault()) {
            clearDefaults(address.getUser().getId(), address.getId());
            address.setDefault(true);
            address = addressRepository.saveAndFlush(address);
        }
        return AddressResponse.from(address);
    }

    private Address find(Long addressId) {
        return addressRepository.findByIdAndUserId(addressId, currentUser.requireUserId())
                .orElseThrow(() -> NotFoundException.of("Address", addressId));
    }

    private void clearDefaults(Long userId, Long exceptId) {
        for (Address a : addressRepository.findByUserIdAndIsDefaultTrue(userId)) {
            if (!a.getId().equals(exceptId)) {
                a.setDefault(false);
                addressRepository.saveAndFlush(a);
            }
        }
    }

    private static void apply(Address a, AddressRequest r) {
        a.setFirstName(r.firstName());
        a.setLastName(r.lastName());
        a.setLine1(r.line1());
        a.setLine2(r.line2());
        a.setCity(r.city());
        a.setState(r.state());
        a.setPincode(r.pincode());
        a.setCountry("India");
        a.setPhone(r.phone());
        a.setEmail(r.email());
    }
}

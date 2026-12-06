package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.order.domain.ShippingAddress;

/** openapi {@code ShippingAddress}; phone rendered as {@code +91XXXXXXXXXX}. */
public record ShippingAddressResponse(String firstName, String lastName, String line1, String line2, String city,
                                      String state, String pincode, String country, String phone, String email) {

    public static ShippingAddressResponse from(ShippingAddress a) {
        if (a == null) {
            return null;
        }
        String phone = a.getPhone();
        if (phone != null && !phone.startsWith("+")) {
            phone = "+91" + phone;
        }
        return new ShippingAddressResponse(a.getFirstName(), a.getLastName(), a.getLine1(), a.getLine2(), a.getCity(),
                a.getState(), a.getPincode(), a.getCountry(), phone, a.getEmail());
    }
}

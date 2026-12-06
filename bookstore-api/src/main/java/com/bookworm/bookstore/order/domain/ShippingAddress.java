package com.bookworm.bookstore.order.domain;

import com.bookworm.bookstore.user.domain.Address;

import jakarta.persistence.Embeddable;

/** Address snapshot embedded in {@link Order} (columns {@code ship_*}). */
@Embeddable
public class ShippingAddress {

    private String firstName;
    private String lastName;
    private String line1;
    private String line2;
    private String city;
    private String state;
    private String pincode;
    private String country = "India";
    private String phone;
    private String email;

    public ShippingAddress() {
    }

    public static ShippingAddress from(Address a) {
        ShippingAddress s = new ShippingAddress();
        s.firstName = a.getFirstName();
        s.lastName = a.getLastName();
        s.line1 = a.getLine1();
        s.line2 = a.getLine2();
        s.city = a.getCity();
        s.state = a.getState();
        s.pincode = a.getPincode();
        s.country = a.getCountry() == null ? "India" : a.getCountry();
        s.phone = a.getPhone();
        s.email = a.getEmail();
        return s;
    }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getLine1() { return line1; }
    public void setLine1(String line1) { this.line1 = line1; }
    public String getLine2() { return line2; }
    public void setLine2(String line2) { this.line2 = line2; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getPincode() { return pincode; }
    public void setPincode(String pincode) { this.pincode = pincode; }
    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}

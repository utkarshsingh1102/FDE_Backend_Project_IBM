package com.bookworm.bookstore.support;

/** Natural keys of docs/sql/data.sql. Look ids up through repositories; never hard-code numeric ids. */
public final class SeedData {

    private SeedData() {
    }

    public static final String ADMIN_EMAIL = "admin@bookworm.in";
    public static final String ADMIN_PASSWORD = "Admin@123";
    public static final String READER_EMAIL = "reader@bookworm.in";
    public static final String READER_PASSWORD = "Reader@123";

    public static final String DEFAULT_STORE_CODE = "BW-ONLINE";
    public static final String CAMPUS_STORE_CODE = "BW-CAMPUS";
    public static final String MAIN_CATALOG_SLUG = "main-catalogue";
    public static final String MEMBERS_CATALOG_SLUG = "members-exclusives";

    public static final int BOOK_COUNT = 26;
    public static final int CATEGORY_COUNT = 23;

    // books (slug / isbn)
    public static final String ART_OF_FOCUS_SLUG = "the-art-of-focus";
    public static final String ART_OF_FOCUS_ISBN = "978-93-90001-01-1";
    public static final String JOY_OF_MINIMALISM_SLUG = "joy-of-minimalism";
    public static final String JOY_OF_MINIMALISM_ISBN = "978-93-90001-07-3";
    public static final String VANISHING_HOUSE_SLUG = "the-vanishing-house";          // eBook ₹99
    public static final String ART_OF_FOCUS_COLLECTORS_SLUG = "the-art-of-focus-collectors-edition"; // members-only
    public static final String BENEATH_THE_STARS_SIGNED_SLUG = "beneath-the-stars-signed-edition";  // members-only

    // categories
    public static final String SELF_HELP_SLUG = "self-help";
    public static final String NON_FICTION_SLUG = "non-fiction";
    public static final String FICTION_SLUG = "fiction";

    // coupons
    public static final String COUPON_WELCOME100 = "WELCOME100";
    public static final String COUPON_READ10 = "READ10";
    public static final String COUPON_BOOKWORM20 = "BOOKWORM20";
    public static final String COUPON_EXPIRED50 = "EXPIRED50";

    // reader history
    public static final String READER_ORDER_NUMBER = "BW-20261115-000001";
    public static final String READER_TXN_REF = "TXNSEED0000001";
    public static final String READER_TRACKING_NUMBER = "BWTRK0000000001";
    public static final String READER_LOCAL_PINCODE = "560001";
    public static final String READER_NATIONAL_PINCODE = "400001";
    public static final String FOLLOWED_AUTHOR_SLUG = "daniel-reed";
}

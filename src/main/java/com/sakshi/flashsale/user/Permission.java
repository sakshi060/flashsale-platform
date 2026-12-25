package com.sakshi.flashsale.user;

// What a user may do; roles are just named bundles of these
public enum Permission {
    PRODUCT_WRITE,      // create and update products
    PRODUCT_DELETE,     // delete products
    SALE_WRITE,         // create flash sales
    ORDER_READ_ANY,     // read any user's order, not just your own
    USER_MANAGE         // change other users' roles
}